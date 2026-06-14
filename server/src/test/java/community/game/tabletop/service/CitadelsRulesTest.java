package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CitadelsRulesTest {
    private final CitadelsRules rules = new CitadelsRules();

    @Test
    void newGameDealsOfficialStartingHandsAndKeepsSecretsInSanitizedState() {
        CitadelsRules.State state = rules.newGame(TabletopGameVariant.CITADELS_BASE, 4);

        assertThat(state.game).isEqualTo("CITADELS");
        assertThat(state.phase).isEqualTo("CHARACTER_SELECTION");
        assertThat(state.players).hasSize(4);
        assertThat(state.players).allSatisfy(player -> {
            assertThat(player.gold).isEqualTo(2);
            assertThat(player.hand).hasSize(4);
        });
        assertThat(state.faceDownRemovedCharacter).isNotNull();
        assertThat(state.faceUpRemovedCharacters).hasSize(2);

        CitadelsRules.State visibleToFirst = rules.sanitize(state, 1);
        assertThat(visibleToFirst.players.get(0).hand).hasSize(4);
        assertThat(visibleToFirst.players.get(1).hand).isEmpty();
        assertThat(visibleToFirst.players.get(1).handCount).isEqualTo(4);
        assertThat(visibleToFirst.availableCharacters).hasSize(state.chooserSeatNo == 1 ? state.availableCharacters.size() : 0);

        CitadelsRules.State broadcastSafe = rules.sanitize(state, null);
        assertThat(broadcastSafe.availableCharacters).isEmpty();
        assertThat(broadcastSafe.players).allSatisfy(player -> assertThat(player.hand).isEmpty());
    }

    @Test
    void characterSelectionStartsTheLowestSelectedCharacterTurn() {
        CitadelsRules.State state = rules.newGame(TabletopGameVariant.CITADELS_BASE, 4);

        while ("CHARACTER_SELECTION".equals(state.phase)) {
            rules.applyAction(state, state.chooserSeatNo, action("CHOOSE_CHARACTER", state.availableCharacters.get(0).code));
        }

        assertThat(state.phase).isEqualTo("TURN_ACTION");
        assertThat(state.activeSeatNo).isBetween(1, 4);
        assertThat(state.activeCharacterCode).isNotBlank();
        assertThat(state.revealedCharacterCodes).contains(state.activeCharacterCode);
        assertThat(state.selectedCharacterSeatNos).hasSize(4);
    }

    @Test
    void botCharacterSelectionRunsUntilTheNextHumanChoice() {
        CitadelsRules.State state = rules.newGame(TabletopGameVariant.CITADELS_BASE, 2, List.of(2));

        rules.applyAction(state, 1, action("CHOOSE_CHARACTER", state.availableCharacters.get(0).code));

        assertThat(state.phase).isEqualTo("CHARACTER_SELECTION");
        assertThat(state.chooserSeatNo).isEqualTo(1);
        assertThat(state.selectionStep).isEqualTo("CHOOSE");
        assertThat(state.players.get(1).characterCodes).hasSize(1);
        assertThat(state.faceDownDiscardedCharacters).hasSize(1);
    }

    @Test
    void botTurnTakesMainActionAndReturnsToHumanSelection() {
        CitadelsRules.State state = playingState("ASSASSIN", 1, "MERCHANT", 2);
        state.botSeatNos.add(2);

        rules.applyAction(state, 1, action("TAKE_GOLD", null));
        rules.applyAction(state, 1, action("END_TURN", null));

        assertThat(state.phase).isEqualTo("CHARACTER_SELECTION");
        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.seatNo).isEqualTo(2);
            assertThat(event.eventType).isIn("TAKE_GOLD", "DRAW_DISTRICTS");
        });
        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.seatNo).isEqualTo(2);
            assertThat(event.eventType).isEqualTo("END_TURN");
        });
    }

    @Test
    void architectBotCompletesCityWithMultipleCheapBuildsBeforeSingleExpensiveCard() {
        CitadelsRules.State state = playingState("ASSASSIN", 1, "ARCHITECT", 2);
        state.botSeatNos.add(2);
        state.districtDeck.clear();
        CitadelsRules.PlayerState bot = state.players.get(1);
        bot.gold = 4;
        bot.city.clear();
        bot.city.addAll(List.of(
                district("PALACE-1", "PALACE", "Palace", "YELLOW", 5),
                district("CASTLE-1", "CASTLE", "Castle", "YELLOW", 4),
                district("TEMPLE-1", "TEMPLE", "Temple", "BLUE", 1),
                district("CATHEDRAL-1", "CATHEDRAL", "Cathedral", "BLUE", 5),
                district("QUARRY-1", "QUARRY", "Quarry", "PURPLE", 5),
                district("DRAGON_GATE-1", "DRAGON_GATE", "Dragon Gate", "PURPLE", 6)
        ));
        bot.hand.clear();
        bot.hand.addAll(List.of(
                district("UNIVERSITY-1", "UNIVERSITY", "University", "PURPLE", 6),
                district("WATCHTOWER-1", "WATCHTOWER", "Watchtower", "RED", 1),
                district("MARKET-1", "MARKET", "Market", "GREEN", 2),
                district("TAVERN-1", "TAVERN", "Tavern", "GREEN", 1)
        ));

        rules.applyAction(state, 1, action("TAKE_GOLD", null));
        rules.applyAction(state, 1, action("END_TURN", null));

        assertThat(bot.city).extracting(card -> card.id)
                .contains("WATCHTOWER-1", "MARKET-1")
                .doesNotContain("UNIVERSITY-1");
        assertThat(bot.city).hasSizeGreaterThanOrEqualTo(8);
        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.eventType).isEqualTo("CITY_COMPLETED");
            assertThat(event.seatNo).isEqualTo(2);
        });
    }

    @Test
    void assassinTargetSkipsThatCharacterWhenCalled() {
        CitadelsRules.State state = playingState("ASSASSIN", 1, "THIEF", 2);

        rules.applyAction(state, 1, action("ASSASSIN_TARGET", "THIEF"));
        rules.applyAction(state, 1, action("TAKE_GOLD", null));
        rules.applyAction(state, 1, action("END_TURN", null));

        assertThat(state.activeSeatNo).isZero();
        assertThat(state.phase).isEqualTo("CHARACTER_SELECTION");
        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.eventType).isEqualTo("CHARACTER_SKIPPED");
            assertThat(event.characterCode).isEqualTo("THIEF");
        });
    }

    @Test
    void thiefReceivesTargetGoldWhenTheTargetCharacterIsCalled() {
        CitadelsRules.State state = playingState("THIEF", 1, "MERCHANT", 2);
        state.players.get(0).gold = 0;
        state.players.get(1).gold = 5;

        rules.applyAction(state, 1, action("THIEF_TARGET", "MERCHANT"));
        rules.applyAction(state, 1, action("TAKE_GOLD", null));
        rules.applyAction(state, 1, action("END_TURN", null));

        assertThat(state.activeSeatNo).isEqualTo(2);
        assertThat(state.players.get(0).gold).isEqualTo(7);
        assertThat(state.players.get(1).gold).isZero();
    }

    @Test
    void buildDistrictRejectsDuplicatesUnlessQuarryIsBuilt() {
        CitadelsRules.State state = playingState("MERCHANT", 1, "KING", 2);
        CitadelsRules.PlayerState player = state.players.get(0);
        player.gold = 10;
        CitadelsRules.DistrictCard firstMarket = district("MARKET-1", "MARKET", "Market", "GREEN", 2);
        CitadelsRules.DistrictCard secondMarket = district("MARKET-2", "MARKET", "Market", "GREEN", 2);
        player.city.add(firstMarket);
        player.hand.add(secondMarket);

        rules.applyAction(state, 1, action("TAKE_GOLD", null));

        assertThatThrownBy(() -> rules.applyAction(state, 1, build(secondMarket.id)))
                .isInstanceOf(BusinessLogicException.class);
        player.city.add(district("QUARRY-1", "QUARRY", "Quarry", "PURPLE", 5));
        rules.applyAction(state, 1, build(secondMarket.id));

        assertThat(player.city).extracting(card -> card.id).contains(secondMarket.id);
    }

    @Test
    void laboratoryAndSmithyResolveAsOncePerTurnDistrictActions() {
        CitadelsRules.State state = playingState("MERCHANT", 1, "KING", 2);
        CitadelsRules.PlayerState player = state.players.get(0);
        player.gold = 2;
        player.city.add(district("LABORATORY-1", "LABORATORY", "Laboratory", "PURPLE", 5));
        player.city.add(district("SMITHY-1", "SMITHY", "Smithy", "PURPLE", 5));
        CitadelsRules.DistrictCard discarded = district("TEMPLE-1", "TEMPLE", "Temple", "BLUE", 1);
        player.hand.clear();
        player.hand.add(discarded);
        state.districtDeck.clear();
        state.districtDeck.addAll(List.of(
                district("MARKET-1", "MARKET", "Market", "GREEN", 2),
                district("CASTLE-1", "CASTLE", "Castle", "YELLOW", 4),
                district("WATCHTOWER-1", "WATCHTOWER", "Watchtower", "RED", 1)
        ));

        rules.applyAction(state, 1, cardsAction("LABORATORY_DISCARD", discarded.id));
        rules.applyAction(state, 1, action("SMITHY_DRAW", null));

        assertThat(player.gold).isEqualTo(2);
        assertThat(player.hand).extracting(card -> card.id)
                .containsExactlyInAnyOrder("MARKET-1", "CASTLE-1", "WATCHTOWER-1");
        assertThat(state.districtDiscard).extracting(card -> card.id).contains(discarded.id);
        assertThatThrownBy(() -> rules.applyAction(state, 1, action("SMITHY_DRAW", null)))
                .isInstanceOf(BusinessLogicException.class);
    }

    @Test
    void botUsesLaboratoryAndSmithyBeforeBuildingFromRefilledHand() {
        CitadelsRules.State state = playingState("ASSASSIN", 1, "MERCHANT", 2);
        state.botSeatNos.add(2);
        CitadelsRules.PlayerState bot = state.players.get(1);
        bot.gold = 2;
        bot.city.clear();
        bot.city.addAll(List.of(
                district("LABORATORY-1", "LABORATORY", "Laboratory", "PURPLE", 5),
                district("SMITHY-1", "SMITHY", "Smithy", "PURPLE", 5),
                district("PALACE-1", "PALACE", "Palace", "YELLOW", 5)
        ));
        bot.hand.clear();
        bot.hand.addAll(List.of(
                district("PALACE-2", "PALACE", "Palace", "YELLOW", 5),
                district("MARKET-1", "MARKET", "Market", "GREEN", 2)
        ));
        state.districtDeck.clear();
        state.districtDeck.addAll(List.of(
                district("WATCHTOWER-1", "WATCHTOWER", "Watchtower", "RED", 1),
                district("TAVERN-1", "TAVERN", "Tavern", "GREEN", 1),
                district("TEMPLE-1", "TEMPLE", "Temple", "BLUE", 1)
        ));

        rules.applyAction(state, 1, action("TAKE_GOLD", null));
        rules.applyAction(state, 1, action("END_TURN", null));

        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.seatNo).isEqualTo(2);
            assertThat(event.eventType).isEqualTo("LABORATORY_DISCARD");
            assertThat(event.cardIds).containsExactly("PALACE-2");
        });
        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.seatNo).isEqualTo(2);
            assertThat(event.eventType).isEqualTo("SMITHY_DRAW");
            assertThat(event.amount).isEqualTo(3);
        });
        assertThat(state.events).anySatisfy(event -> {
            assertThat(event.seatNo).isEqualTo(2);
            assertThat(event.eventType).isEqualTo("BUILD_DISTRICT");
        });
        assertThat(bot.city).extracting(card -> card.id)
                .doesNotContain("PALACE-2")
                .containsAnyOf("MARKET-1", "WATCHTOWER-1", "TAVERN-1", "TEMPLE-1");
        assertThat(state.districtDiscard).extracting(card -> card.id).contains("PALACE-2");
    }

    @Test
    void warlordCanDestroyOwnDistrictAfterMainAction() {
        CitadelsRules.State state = playingState("WARLORD", 1, "KING", 2);
        CitadelsRules.PlayerState warlord = state.players.get(0);
        CitadelsRules.DistrictCard target = district("TEMPLE-1", "TEMPLE", "Temple", "BLUE", 1);
        warlord.gold = 0;
        warlord.city.add(target);
        state.actionTaken = true;

        rules.applyAction(state, 1, targetCardAction("WARLORD_DESTROY", 1, target.id));

        assertThat(warlord.city).isEmpty();
        assertThat(warlord.gold).isZero();
        assertThat(state.districtDiscard).extracting(card -> card.id).contains(target.id);
    }

    @Test
    void warlordDestructionIsAnEndOfTurnAbility() {
        CitadelsRules.State state = playingState("WARLORD", 1, "KING", 2);
        CitadelsRules.PlayerState warlord = state.players.get(0);
        CitadelsRules.DistrictCard destroyed = district("TEMPLE-1", "TEMPLE", "Temple", "BLUE", 1);
        CitadelsRules.DistrictCard buildAfterDestroy = district("MARKET-1", "MARKET", "Market", "GREEN", 2);
        warlord.gold = 5;
        warlord.city.add(destroyed);
        warlord.hand.add(buildAfterDestroy);
        state.actionTaken = true;

        rules.applyAction(state, 1, targetCardAction("WARLORD_DESTROY", 1, destroyed.id));

        assertThatThrownBy(() -> rules.applyAction(state, 1, build(buildAfterDestroy.id)))
                .isInstanceOf(BusinessLogicException.class);
        assertThatThrownBy(() -> rules.applyAction(state, 1, action("COLLECT_COLOR_INCOME", null)))
                .isInstanceOf(BusinessLogicException.class);
    }

    @Test
    void graveyardSaveIsAnOptionalPendingChoiceAfterWarlordDestruction() {
        CitadelsRules.State state = playingState("WARLORD", 1, "KING", 2);
        CitadelsRules.PlayerState warlord = state.players.get(0);
        CitadelsRules.PlayerState target = state.players.get(1);
        CitadelsRules.DistrictCard graveyard = district("GRAVEYARD-1", "GRAVEYARD", "Graveyard", "PURPLE", 5);
        CitadelsRules.DistrictCard destroyed = district("TEMPLE-1", "TEMPLE", "Temple", "BLUE", 1);
        warlord.gold = 3;
        target.gold = 2;
        target.city.add(graveyard);
        target.city.add(destroyed);
        state.actionTaken = true;

        rules.applyAction(state, 1, targetCardAction("WARLORD_DESTROY", 2, destroyed.id));

        assertThat(state.phase).isEqualTo("GRAVEYARD_CHOICE");
        assertThat(state.pendingGraveyardSeatNo).isEqualTo(2);
        assertThat(state.pendingGraveyardCard.id).isEqualTo(destroyed.id);
        assertThat(target.city).extracting(card -> card.id).doesNotContain(destroyed.id);

        rules.applyAction(state, 2, action("GRAVEYARD_KEEP", null));

        assertThat(state.phase).isEqualTo("TURN_ACTION");
        assertThat(target.gold).isEqualTo(1);
        assertThat(target.hand).extracting(card -> card.id).contains(destroyed.id);
        assertThat(state.districtDiscard).extracting(card -> card.id).doesNotContain(destroyed.id);
    }

    @Test
    void finalTieBreakUsesDistrictScoreBeforeGold() {
        CitadelsRules.State state = playingState("WARLORD", 1, "KING", 2);
        CitadelsRules.PlayerState highDistrictScore = state.players.get(0);
        CitadelsRules.PlayerState highGold = state.players.get(1);
        highDistrictScore.gold = 0;
        highGold.gold = 10;
        highDistrictScore.city.clear();
        highDistrictScore.city.add(district("PALACE-1", "PALACE", "Palace", "YELLOW", 10));
        highGold.city.clear();
        for (int index = 1; index <= 8; index++) {
            highGold.city.add(district("DISTRICT-" + index, "DISTRICT-" + index, "District " + index, "BLUE", 1));
        }
        state.finalRound = true;
        state.firstCompletedSeatNo = 1;
        state.actionTaken = true;

        rules.applyAction(state, 1, action("END_TURN", null));

        assertThat(state.phase).isEqualTo("FINISHED");
        assertThat(highDistrictScore.score).isEqualTo(highGold.score);
        assertThat(highDistrictScore.districtScore).isGreaterThan(highGold.districtScore);
        assertThat(state.winnerSeatNo).isEqualTo(1);
    }

    private CitadelsRules.State playingState(String firstCharacter, int firstSeatNo, String secondCharacter, int secondSeatNo) {
        CitadelsRules.State state = rules.newGame(TabletopGameVariant.CITADELS_BASE, 2);
        state.phase = "TURN_ACTION";
        state.roundNo = 1;
        state.availableCharacters.clear();
        state.faceUpRemovedCharacters.clear();
        state.faceDownRemovedCharacter = null;
        state.selectionQueue.clear();
        state.selectionQueueIndex = 0;
        state.chooserSeatNo = 0;
        state.selectionStep = null;
        state.selectedCharacterSeatNos.clear();
        state.selectedCharacterSeatNos.put(firstCharacter, firstSeatNo);
        state.selectedCharacterSeatNos.put(secondCharacter, secondSeatNo);
        state.players.forEach(player -> player.characterCodes.clear());
        state.players.get(firstSeatNo - 1).characterCodes.add(firstCharacter);
        state.players.get(secondSeatNo - 1).characterCodes.add(secondCharacter);
        state.activeSeatNo = firstSeatNo;
        state.activeCharacterCode = firstCharacter;
        state.turnCharacterRank = rank(firstCharacter);
        state.actionTaken = false;
        state.incomeTaken = false;
        state.characterAbilityUsed = false;
        state.events.clear();
        return state;
    }

    private int rank(String characterCode) {
        List<String> order = List.of("ASSASSIN", "THIEF", "MAGICIAN", "KING", "BISHOP", "MERCHANT", "ARCHITECT", "WARLORD");
        return order.indexOf(characterCode) + 1;
    }

    private TabletopGameRoomDto.ActionRequest action(String actionType, String pieceCode) {
        return new TabletopGameRoomDto.ActionRequest(actionType, pieceCode, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    private TabletopGameRoomDto.ActionRequest build(String cardId) {
        return new TabletopGameRoomDto.ActionRequest("BUILD_DISTRICT", null, null, null, null, null, null, List.of(cardId), null, null, null, null, null, null, null, null, null, null);
    }

    private TabletopGameRoomDto.ActionRequest cardsAction(String actionType, String cardId) {
        return new TabletopGameRoomDto.ActionRequest(actionType, null, null, null, null, null, null, List.of(cardId), null, null, null, null, null, null, null, null, null, null);
    }

    private TabletopGameRoomDto.ActionRequest targetCardAction(String actionType, int targetSeatNo, String cardId) {
        return new TabletopGameRoomDto.ActionRequest(actionType, null, null, null, null, null, null, List.of(cardId), null, null, null, null, targetSeatNo, null, null, null, null, null);
    }

    private CitadelsRules.DistrictCard district(String id, String templateCode, String name, String color, int cost) {
        CitadelsRules.DistrictCard card = new CitadelsRules.DistrictCard();
        card.id = id;
        card.templateCode = templateCode;
        card.name = name;
        card.color = color;
        card.cost = cost;
        return card;
    }
}
