package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MaheRulesTest {

    @Test
    void variantPlayerCountsAreValidatedByTheRuleEngine() {
        MaheRules rules = fixedDiceRules(1);

        assertThrows(BusinessLogicException.class, () -> rules.newGame(TabletopGameVariant.MAHE_BASE, 1));
        assertThrows(BusinessLogicException.class, () -> rules.newGame(TabletopGameVariant.MAHE_BASE, 8));
        assertThrows(BusinessLogicException.class, () -> rules.newGame(TabletopGameVariant.CATAN_BASE, 3));

        MaheRules.State state = rules.newGame(TabletopGameVariant.MAHE_BASE, 7);

        assertThat(state.variantCode).isEqualTo("BASE");
        assertThat(state.variantName).isEqualTo("본게임");
        assertThat(state.playerCount).isEqualTo(7);
    }

    @Test
    void playerMayStopAfterSafeRollAndMoveByDiceCountMultiplier() {
        MaheRules rules = fixedDiceRules(3);
        MaheRules.State state = rules.newGame(2);

        rules.applyAction(state, 1, action("ROLL_DIE", null));
        rules.applyAction(state, 1, action("STOP_ROLLING", null));

        assertThat(state.turtles.stream().filter(turtle -> turtle.seatNo == 1).findFirst().orElseThrow().position)
                .isEqualTo(3);
        assertThat(state.activeSeatNo).isEqualTo(2);
        assertThat(state.phase).isEqualTo("ROLLING");
    }

    @Test
    void wrongPlayerRollIsRejectedWithoutChangingTurnOrDice() {
        MaheRules rules = fixedDiceRules(3);
        MaheRules.State state = rules.newGame(2);

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 2, action("ROLL_DIE", null)));

        assertThat(state.phase).isEqualTo("ROLLING");
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.decisionSeatNo).isEqualTo(1);
        assertThat(state.dice).isEmpty();
        assertThat(state.diceSum).isZero();
        assertThat(state.moveHistory).isEmpty();
    }

    @Test
    void sumOverSevenBustsAndReturnsMovingTurtleToStart() {
        MaheRules rules = fixedDiceRules(6, 2);
        MaheRules.State state = rules.newGame(2);

        rules.applyAction(state, 1, action("ROLL_DIE", null));
        rules.applyAction(state, 1, action("ROLL_DIE", null));

        assertThat(state.turtles.stream().filter(turtle -> turtle.seatNo == 1).findFirst().orElseThrow().position)
                .isZero();
        assertThat(state.activeSeatNo).isEqualTo(2);
        assertThat(state.moveHistory.get(state.moveHistory.size() - 1).actionType).isEqualTo("BUST");
    }

    @Test
    void topTurtleChoosesDiceCountForCarriedBottomTurtle() {
        MaheRules rules = fixedDiceRules(3, 3);
        MaheRules.State state = rules.newGame(2);

        rules.applyAction(state, 1, action("ROLL_DIE", null));
        rules.applyAction(state, 1, action("STOP_ROLLING", null));
        rules.applyAction(state, 2, action("ROLL_DIE", null));
        rules.applyAction(state, 2, action("STOP_ROLLING", null));

        assertThat(state.phase).isEqualTo("CHOOSE_DICE_COUNT");
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.decisionSeatNo).isEqualTo(2);
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("CHOOSE_DICE_COUNT", 1)));

        rules.applyAction(state, 2, action("CHOOSE_DICE_COUNT", 2));

        assertThat(state.phase).isEqualTo("ROLLING");
        assertThat(state.activeSeatNo).isEqualTo(2);
        assertThat(state.turtles.stream().filter(turtle -> turtle.seatNo == 1).findFirst().orElseThrow().position)
                .isEqualTo(15);
        assertThat(state.turtles.stream().filter(turtle -> turtle.seatNo == 2).findFirst().orElseThrow().position)
                .isEqualTo(15);
        assertThat(state.stacks.stream().filter(stack -> stack.position == 15).findFirst().orElseThrow().seatNos)
                .containsExactly(1, 2);
        assertThat(state.moveHistory.get(state.moveHistory.size() - 1).actionType).isEqualTo("MOVE");
        assertThat(state.moveHistory.get(state.moveHistory.size() - 1).diceCount).isEqualTo(2);
        assertThat(state.moveHistory.get(state.moveHistory.size() - 1).steps).isEqualTo(12);
    }

    @Test
    void carriedTurtleDecisionPhaseRejectsNormalDiceActions() {
        MaheRules rules = fixedDiceRules(3, 3);
        MaheRules.State state = rules.newGame(2);

        rules.applyAction(state, 1, action("ROLL_DIE", null));
        rules.applyAction(state, 1, action("STOP_ROLLING", null));
        rules.applyAction(state, 2, action("ROLL_DIE", null));
        rules.applyAction(state, 2, action("STOP_ROLLING", null));

        assertThat(state.phase).isEqualTo("CHOOSE_DICE_COUNT");
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.decisionSeatNo).isEqualTo(2);
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("ROLL_DIE", null)));
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("STOP_ROLLING", null)));
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 2, action("ROLL_DIE", null)));
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 2, action("STOP_ROLLING", null)));
    }

    @Test
    void carriedDiceCountRejectsOutOfRangeChoiceWithoutRollingOrMoving() {
        MaheRules rules = fixedDiceRules(3);
        MaheRules.State state = rules.newGame(2);
        state.phase = "CHOOSE_DICE_COUNT";
        state.activeSeatNo = 1;
        state.decisionSeatNo = 2;
        placeStackAt(state, 5, 1, 2);

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 2, action("CHOOSE_DICE_COUNT", 4)));

        assertThat(state.phase).isEqualTo("CHOOSE_DICE_COUNT");
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.decisionSeatNo).isEqualTo(2);
        assertThat(state.dice).isEmpty();
        assertThat(state.diceSum).isZero();
        assertThat(state.forcedDiceCount).isNull();
        assertThat(turtlePosition(state, 1)).isEqualTo(5);
        assertThat(turtlePosition(state, 2)).isEqualTo(5);
        assertThat(state.stacks.stream().filter(stack -> stack.position == 5).findFirst().orElseThrow().seatNos)
                .containsExactly(1, 2);
        assertThat(state.moveHistory).isEmpty();
    }

    @Test
    void carriedTopTurtleScoresEggWhenTheStackCrossesTheFinishLine() {
        MaheRules rules = fixedDiceRules(1);
        MaheRules.State state = rules.newGame(2);
        state.phase = "CHOOSE_DICE_COUNT";
        state.activeSeatNo = 1;
        state.decisionSeatNo = 2;
        state.currentEgg = 5;
        state.eggDeck.clear();
        state.eggDeck.add(3);
        placeStackAt(state, 20, 1, 2);

        rules.applyAction(state, 2, action("CHOOSE_DICE_COUNT", 1));

        assertThat(turtlePosition(state, 1)).isZero();
        assertThat(turtlePosition(state, 2)).isZero();
        assertThat(state.scores.get(0).score).isZero();
        assertThat(state.scores.get(0).cards).isEmpty();
        assertThat(state.scores.get(1).score).isEqualTo(5);
        assertThat(state.scores.get(1).cards).containsExactly(5);
        assertThat(state.currentEgg).isEqualTo(3);
        assertThat(state.moveHistory.get(state.moveHistory.size() - 2).actionType).isEqualTo("MOVE");
        assertThat(state.moveHistory.get(state.moveHistory.size() - 1).actionType).isEqualTo("SCORE");
        assertThat(state.moveHistory.get(state.moveHistory.size() - 1).actorSeatNo).isEqualTo(2);
    }

    @Test
    void carriedStackBustReturnsOnlyTheMovingSegmentToStart() {
        MaheRules rules = fixedDiceRules(6, 2);
        MaheRules.State state = rules.newGame(3);
        state.phase = "CHOOSE_DICE_COUNT";
        state.activeSeatNo = 2;
        state.decisionSeatNo = 3;
        placeStackAt(state, 5, 1, 2, 3);

        rules.applyAction(state, 3, action("CHOOSE_DICE_COUNT", 2));

        assertThat(turtlePosition(state, 1)).isEqualTo(5);
        assertThat(turtlePosition(state, 2)).isZero();
        assertThat(turtlePosition(state, 3)).isZero();
        assertThat(state.stacks.stream().filter(stack -> stack.position == 5).findFirst().orElseThrow().seatNos)
                .containsExactly(1);
        assertThat(state.phase).isEqualTo("ROLLING");
        assertThat(state.activeSeatNo).isEqualTo(3);
        assertThat(state.moveHistory.get(state.moveHistory.size() - 1).actionType).isEqualTo("BUST");
        assertThat(state.moveHistory.get(state.moveHistory.size() - 1).actorSeatNo).isEqualTo(3);
    }

    @Test
    void tiedEggScoresUseMoreCardsAsTiebreaker() {
        MaheRules rules = fixedDiceRules(1);
        MaheRules.State state = rules.newGame(3);
        state.scores.get(0).cards = new java.util.ArrayList<>(List.of(6, 6));
        state.scores.get(0).score = 12;
        state.scores.get(1).cards = new java.util.ArrayList<>(List.of(4, 4, 4));
        state.scores.get(1).score = 12;
        state.scores.get(2).cards = new java.util.ArrayList<>(List.of(5));
        state.scores.get(2).score = 5;
        state.eggDeck.clear();
        state.currentEgg = 1;
        state.finalEggRound = true;
        state.phase = "ROLLING";
        state.activeSeatNo = 3;
        placeTurtleAt(state, 3, 20);

        rules.applyAction(state, 3, action("ROLL_DIE", null));
        rules.applyAction(state, 3, action("STOP_ROLLING", null));

        assertThat(state.phase).isEqualTo("FINISHED");
        assertThat(state.scores.get(0).winner).isFalse();
        assertThat(state.scores.get(1).winner).isTrue();
        assertThat(state.scores.get(2).winner).isFalse();
    }

    @Test
    void finalSevenEggRoundStartsAfterTheLastDeckCardIsClaimed() {
        MaheRules rules = fixedDiceRules(1);
        MaheRules.State state = rules.newGame(2);
        state.eggDeck.clear();
        state.currentEgg = 2;
        state.phase = "ROLLING";
        state.activeSeatNo = 1;
        placeTurtleAt(state, 1, 20);

        rules.applyAction(state, 1, action("ROLL_DIE", null));
        rules.applyAction(state, 1, action("STOP_ROLLING", null));

        assertThat(state.phase).isEqualTo("ROLLING");
        assertThat(state.currentEgg).isEqualTo(7);
        assertThat(state.finalEggRound).isTrue();
        assertThat(state.scores.get(0).cards).containsExactly(2);
    }

    @Test
    void finalSevenEggRoundFinishesAfterTheRewardIsClaimed() {
        MaheRules rules = fixedDiceRules(1);
        MaheRules.State state = rules.newGame(2);
        state.eggDeck.clear();
        state.currentEgg = 7;
        state.finalEggRound = true;
        state.phase = "ROLLING";
        state.activeSeatNo = 1;
        placeTurtleAt(state, 1, 20);

        rules.applyAction(state, 1, action("ROLL_DIE", null));
        rules.applyAction(state, 1, action("STOP_ROLLING", null));

        assertThat(state.phase).isEqualTo("FINISHED");
        assertThat(state.currentEgg).isNull();
        assertThat(state.scores.get(0).cards).containsExactly(7);
        assertThat(state.scores.get(0).winner).isTrue();
    }

    @Test
    void botSeatsPlayUntilTheNextHumanDecision() {
        MaheRules rules = fixedDiceRules(3);
        MaheRules.State state = rules.newGame(TabletopGameVariant.MAHE_BASE, 2, List.of(2));

        rules.applyAction(state, 1, action("ROLL_DIE", null));
        rules.applyAction(state, 1, action("STOP_ROLLING", null));

        assertThat(state.botSeatNos).containsExactly(2);
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.phase).isEqualTo("ROLLING");
        assertThat(state.moveHistory)
                .extracting(record -> record.actorSeatNo)
                .contains(2);
        assertThat(turtlePosition(state, 2)).isGreaterThan(0);
    }

    @Test
    void botStopsWhenCurrentSafeRollAlreadyScoresEgg() {
        MaheRules rules = fixedDiceRules(1, 6);
        MaheRules.State state = rules.newGame(TabletopGameVariant.MAHE_BASE, 2, List.of(2));
        state.phase = "ROLLING";
        state.activeSeatNo = 2;
        state.decisionSeatNo = 2;
        state.currentEgg = 5;
        state.dice.clear();
        state.diceSum = 0;
        state.moveHistory.clear();
        placeTurtleAt(state, 2, 20);

        rules.playBots(state);

        assertThat(state.moveHistory.stream()
                .filter(record -> record.actorSeatNo == 2 && "ROLL_DIE".equals(record.actionType))
                .count()).isEqualTo(1);
        assertThat(state.moveHistory)
                .extracting(record -> record.actionType)
                .containsExactly("ROLL_DIE", "MOVE", "SCORE");
        assertThat(state.scores.get(1).score).isEqualTo(5);
        assertThat(state.scores.get(1).cards).containsExactly(5);
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.phase).isEqualTo("ROLLING");
    }

    private MaheRules fixedDiceRules(int... values) {
        AtomicInteger index = new AtomicInteger();
        List<Integer> dice = java.util.Arrays.stream(values).boxed().collect(Collectors.toList());
        return new MaheRules(() -> dice.get(Math.min(index.getAndIncrement(), dice.size() - 1)));
    }

    private void placeTurtleAt(MaheRules.State state, int seatNo, int position) {
        state.turtles.stream()
                .filter(turtle -> turtle.seatNo == seatNo)
                .findFirst()
                .orElseThrow()
                .position = position;
        state.stacks.removeIf(stack -> stack.seatNos.contains(seatNo));
        MaheRules.PositionStack stack = new MaheRules.PositionStack();
        stack.position = position;
        stack.seatNos.add(seatNo);
        state.stacks.add(stack);
    }

    private void placeStackAt(MaheRules.State state, int position, int... seatNos) {
        for (int seatNo : seatNos) {
            state.turtles.stream()
                    .filter(turtle -> turtle.seatNo == seatNo)
                    .findFirst()
                    .orElseThrow()
                    .position = position;
        }
        state.stacks.removeIf(stack -> {
            for (int seatNo : seatNos) {
                if (stack.seatNos.contains(seatNo)) {
                    return true;
                }
            }
            return false;
        });
        MaheRules.PositionStack stack = new MaheRules.PositionStack();
        stack.position = position;
        for (int seatNo : seatNos) {
            stack.seatNos.add(seatNo);
        }
        state.stacks.add(stack);
    }

    private int turtlePosition(MaheRules.State state, int seatNo) {
        return state.turtles.stream()
                .filter(turtle -> turtle.seatNo == seatNo)
                .findFirst()
                .orElseThrow()
                .position;
    }

    private TabletopGameRoomDto.ActionRequest action(String actionType, Integer diceCount) {
        return new TabletopGameRoomDto.ActionRequest(actionType, null, null, null, null, null, diceCount, null, null, null, null, null, null, null, null, null, null, null);
    }
}
