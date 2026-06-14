package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SixNimmtRulesTest {

    @Test
    void variantPlayerCountsAreValidated() {
        SixNimmtRules rules = new SixNimmtRules();

        assertThrows(BusinessLogicException.class, () -> rules.newGame(TabletopGameVariant.SIX_NIMMT_BASE, 1));
        assertThrows(BusinessLogicException.class, () -> rules.newGame(TabletopGameVariant.SIX_NIMMT_BASE, 11));
        assertThrows(BusinessLogicException.class, () -> rules.newGame(TabletopGameVariant.CATAN_BASE, 3));

        SixNimmtRules.State state = rules.newGame(TabletopGameVariant.SIX_NIMMT_BASE, 10);

        assertThat(state.phase).isEqualTo("SELECTING");
        assertThat(state.rows).hasSize(4);
        assertThat(state.players).hasSize(10);
        assertThat(state.players).allSatisfy(player -> assertThat(player.hand).hasSize(10));
    }

    @Test
    void bullHeadValuesFollowOfficialDistribution() {
        SixNimmtRules rules = new SixNimmtRules();

        assertThat(rules.bulls(55)).isEqualTo(7);
        assertThat(rules.bulls(11)).isEqualTo(5);
        assertThat(rules.bulls(10)).isEqualTo(3);
        assertThat(rules.bulls(5)).isEqualTo(2);
        assertThat(rules.bulls(1)).isEqualTo(1);
    }

    @Test
    void lowerThanAllRowsRequiresPlayerToChooseTakenRowThenResumesResolution() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        setRows(state, row(20), row(40), row(60), row(80));
        state.players.get(0).hand = cards(10, 12);
        state.players.get(1).hand = cards(90, 91);

        rules.applyAction(state, 1, select("C10"));
        rules.applyAction(state, 2, select("C90"));

        assertThat(state.phase).isEqualTo("ROW_CHOICE");
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.pendingCard.value).isEqualTo(10);

        rules.applyAction(state, 1, chooseRow(0));

        assertThat(state.phase).isEqualTo("SELECTING");
        assertThat(state.rows.get(0).cards).extracting(card -> card.value).containsExactly(10);
        assertThat(state.rows.get(3).cards).extracting(card -> card.value).containsExactly(80, 90);
        assertThat(state.players.get(0).roundPenalty).isEqualTo(3);
    }

    @Test
    void compatibleRowHintIsIgnoredWhenOfficialLowestDifferenceChoosesAnotherRow() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        setRows(state, row(10), row(20), row(30), row(80));
        state.players.get(0).hand = cards(25, 26);
        state.players.get(1).hand = cards(90, 91);

        rules.applyAction(state, 1, select("C25", 0));
        rules.applyAction(state, 2, select("C90"));

        assertThat(state.phase).isEqualTo("SELECTING");
        assertThat(state.rows.get(0).cards).extracting(card -> card.value).containsExactly(10);
        assertThat(state.rows.get(1).cards).extracting(card -> card.value).containsExactly(20, 25);
        assertThat(state.rows.get(3).cards).extracting(card -> card.value).containsExactly(80, 90);
    }

    @Test
    void automaticBestRowIsUsedWhenMultipleRowsCanAcceptTheCard() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        setRows(state, row(10), row(20), row(30), row(80));
        state.players.get(0).hand = cards(25, 26);
        state.players.get(1).hand = cards(90, 91);

        rules.applyAction(state, 1, select("C25"));
        rules.applyAction(state, 2, select("C90"));

        assertThat(state.phase).isEqualTo("SELECTING");
        assertThat(state.rows.get(0).cards).extracting(card -> card.value).containsExactly(10);
        assertThat(state.rows.get(1).cards).extracting(card -> card.value).containsExactly(20, 25);
        assertThat(state.rows.get(3).cards).extracting(card -> card.value).containsExactly(80, 90);
    }

    @Test
    void emitsResolutionStepAfterEachCardPlacement() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        List<SixNimmtRules.State> steps = new ArrayList<>();
        setRows(state, row(10), row(20), row(30), row(80));
        state.players.get(0).hand = cards(25, 26);
        state.players.get(1).hand = cards(90, 91);

        rules.applyAction(state, 1, select("C25"), step -> steps.add(rules.sanitize(step, null)));
        rules.applyAction(state, 2, select("C90"), step -> steps.add(rules.sanitize(step, null)));

        assertThat(steps).hasSize(2);
        assertThat(steps.get(0).rows.get(1).cards).extracting(card -> card.value).containsExactly(20, 25);
        assertThat(steps.get(0).rows.get(3).cards).extracting(card -> card.value).containsExactly(80);
        assertThat(steps.get(1).rows.get(3).cards).extracting(card -> card.value).containsExactly(80, 90);
    }

    @Test
    void fivePlayerTurnResolvesOncePerSeatAndAdvancesExactlyOneTurn() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(5);
        List<SixNimmtRules.State> steps = new ArrayList<>();
        setRows(state, row(10), row(20), row(40), row(60));
        state.players.get(0).hand = cards(25, 26);
        state.players.get(1).hand = cards(35, 36);
        state.players.get(2).hand = cards(45, 46);
        state.players.get(3).hand = cards(55, 56);
        state.players.get(4).hand = cards(65, 66);

        rules.applyAction(state, 1, select("C25"), step -> steps.add(rules.sanitize(step, null)));
        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, select("C26")));
        rules.applyAction(state, 2, select("C35"), step -> steps.add(rules.sanitize(step, null)));
        rules.applyAction(state, 3, select("C45"), step -> steps.add(rules.sanitize(step, null)));
        rules.applyAction(state, 4, select("C55"), step -> steps.add(rules.sanitize(step, null)));
        rules.applyAction(state, 5, select("C65"), step -> steps.add(rules.sanitize(step, null)));

        assertThat(steps).hasSize(5);
        assertThat(state.phase).isEqualTo("SELECTING");
        assertThat(state.turnNo).isEqualTo(2);
        assertThat(state.activeSeatNo).isZero();
        assertThat(state.selectedSeatNos).isEmpty();
        assertThat(state.players).allSatisfy(player -> {
            assertThat(player.selectedCard).isNull();
            assertThat(player.hand).hasSize(1);
        });
        assertThat(state.rows.get(0).cards).extracting(card -> card.value).containsExactly(10);
        assertThat(state.rows.get(1).cards).extracting(card -> card.value).containsExactly(20, 25, 35);
        assertThat(state.rows.get(2).cards).extracting(card -> card.value).containsExactly(40, 45, 55);
        assertThat(state.rows.get(3).cards).extracting(card -> card.value).containsExactly(60, 65);
    }

    @Test
    void eventNumbersRemainMonotonicAfterHistoryTrim() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        setRows(state, row(10), row(20), row(40), row(60));
        state.players.get(0).hand = cards(25);
        state.players.get(1).hand = cards(35);
        state.events.clear();
        for (int eventNo = 41; eventNo <= 120; eventNo++) {
            state.events.add(event(eventNo));
        }

        rules.applyAction(state, 1, select("C25"));

        assertThat(state.events).hasSize(80);
        assertThat(state.events).extracting(item -> item.eventNo).doesNotHaveDuplicates();
        assertThat(state.events.get(state.events.size() - 1).eventNo).isEqualTo(121);
    }

    @Test
    void simulatedFivePlayerGameCompletesWithStableActionFlow() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = rules.newGame(TabletopGameVariant.SIX_NIMMT_BASE, 5);
        int actions = 0;

        while (!"FINISHED".equals(state.phase) && actions < 1000) {
            assertEventNumbersStable(state);
            if ("SELECTING".equals(state.phase)) {
                int selectedBefore = state.selectedSeatNos.size();
                for (SixNimmtRules.PlayerState player : state.players) {
                    if (!"SELECTING".equals(state.phase)) {
                        break;
                    }
                    if (state.selectedSeatNos.contains(player.seatNo)) {
                        continue;
                    }
                    assertThat(player.hand).isNotEmpty();
                    rules.applyAction(state, player.seatNo, select(player.hand.get(0).id));
                    actions++;
                    assertThat(state.selectedSeatNos).doesNotHaveDuplicates();
                    assertEventNumbersStable(state);
                }
                assertThat(actions).isGreaterThan(selectedBefore);
                continue;
            }
            assertThat(state.phase).isEqualTo("ROW_CHOICE");
            rules.applyAction(state, state.activeSeatNo, chooseRow(lowestPenaltyRowIndex(state)));
            actions++;
        }

        assertThat(actions).isLessThan(1000);
        assertThat(state.phase).isEqualTo("FINISHED");
        assertEventNumbersStable(state);
    }

    @Test
    void selectedCardIsRemovedFromViewerHandBeforeEveryoneReveals() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        setRows(state, row(10), row(40), row(60), row(80));
        state.players.get(0).hand = cards(25, 26);
        state.players.get(1).hand = cards(90, 91);

        rules.applyAction(state, 1, select("C25"));
        SixNimmtRules.State visible = rules.sanitize(state, 1);

        assertThat(visible.selectedSeatNos).containsExactly(1);
        assertThat(visible.players.get(0).selected).isTrue();
        assertThat(visible.players.get(0).selectedCard.value).isEqualTo(25);
        assertThat(visible.players.get(0).hand).extracting(card -> card.value).containsExactly(26);
        assertThat(visible.players.get(1).hand).isEmpty();
    }

    @Test
    void sanitizerHidesSelectedCardValuesUntilReveal() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        setRows(state, row(10), row(40), row(60), row(80));
        state.players.get(0).hand = cards(25, 26);
        state.players.get(1).hand = cards(90, 91);

        rules.applyAction(state, 1, select("C25"));
        SixNimmtRules.State visible = rules.sanitize(state, 2);
        List<SixNimmtRules.Event> selectionEvents = visible.events.stream()
                .filter(event -> "SELECT_CARD".equals(event.eventType))
                .collect(Collectors.toList());

        assertThat(selectionEvents).hasSize(1);
        assertThat(selectionEvents.get(0).seatNo).isEqualTo(1);
        assertThat(selectionEvents.get(0).cardValue).isNull();
        assertThat(selectionEvents.get(0).cardBulls).isNull();
        assertThat(visible.players.get(0).selected).isTrue();
        assertThat(visible.players.get(0).hand).isEmpty();
    }

    @Test
    void sixthCardTakesTheExistingFiveCardsAndCanFinishAtSixtySixPenalty() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        setRows(state, row(10, 20, 30, 40, 45), row(60), row(70), row(80));
        state.players.get(0).totalPenalty = 65;
        state.players.get(0).hand = cards(50);
        state.players.get(1).hand = cards(51);

        rules.applyAction(state, 1, select("C50"));
        rules.applyAction(state, 2, select("C51"));

        assertThat(state.phase).isEqualTo("FINISHED");
        assertThat(state.players.get(0).totalPenalty).isGreaterThanOrEqualTo(66);
        assertThat(state.rows.get(0).cards).extracting(card -> card.value).containsExactly(50, 51);
        assertThat(state.players.get(1).winner).isTrue();
    }

    @Test
    void sanitizerOnlyShowsTheViewersHandAndSelectedCard() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        state.players.get(0).hand = cards(12, 13);
        state.players.get(0).selectedCard = card(14);
        state.players.get(1).hand = cards(30, 31);

        SixNimmtRules.State visible = rules.sanitize(state, 1);

        assertThat(visible.players.get(0).hand).extracting(item -> item.value).containsExactly(12, 13);
        assertThat(visible.players.get(0).selectedCard.value).isEqualTo(14);
        assertThat(visible.players.get(1).hand).isEmpty();
        assertThat(visible.players.get(1).handCount).isEqualTo(2);
    }

    @Test
    void botSeatsSelectCardsAfterTheHumanSelectionAndWaitForNextHumanTurn() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        state.botSeatNos = new ArrayList<>(List.of(2));
        setRows(state, row(10), row(20), row(40), row(60));
        state.players.get(0).hand = cards(25, 26);
        state.players.get(1).hand = cards(35, 90);
        List<SixNimmtRules.State> steps = new ArrayList<>();

        rules.applyAction(state, 1, select("C25"), step -> steps.add(rules.sanitize(step, null)));

        assertThat(state.phase).isEqualTo("SELECTING");
        assertThat(state.turnNo).isEqualTo(2);
        assertThat(state.selectedSeatNos).containsExactly(2);
        assertThat(player(state, 1).hand).extracting(card -> card.value).containsExactly(26);
        assertThat(player(state, 2).hand).isEmpty();
        assertThat(player(state, 2).selectedCard).isNotNull();
        assertThat(steps).isNotEmpty();
        assertThat(state.events).extracting(event -> event.eventType).contains("SELECT_CARD", "REVEAL", "NEXT_TURN");
    }

    @Test
    void botSeatChoosesTheLowestPenaltyRowWhenItsCardIsBelowAllRows() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        state.botSeatNos = new ArrayList<>(List.of(2));
        setRows(state, row(55), row(41), row(60, 65), row(80));
        state.players.get(0).hand = cards(90, 91);
        state.players.get(1).hand = cards(10, 11);

        rules.applyAction(state, 1, select("C90"));

        assertThat(state.phase).isEqualTo("SELECTING");
        assertThat(state.rows.get(1).cards).extracting(card -> card.value).containsExactly(10);
        assertThat(player(state, 2).roundPenalty).isEqualTo(1);
    }

    @Test
    void botSeatUsesLowResetCardWhenEveryCardIsBelowAllRows() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        state.botSeatNos = new ArrayList<>(List.of(2));
        setRows(state, row(50), row(70), row(80), row(90));
        state.players.get(0).hand = cards(100);
        state.players.get(1).hand = cards(10, 41);

        rules.applyAction(state, 1, select("C100"));

        assertThat(state.rows)
                .flatExtracting(row -> row.cards)
                .extracting(card -> card.value)
                .contains(10)
                .doesNotContain(41);
    }

    @Test
    void botSeatAvoidsCreatingTheFifthCardWhenSafeAlternativeExists() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        state.botSeatNos = new ArrayList<>(List.of(2));
        setRows(state, row(10, 20, 30, 54), row(60), row(80), row(100));
        state.players.get(0).hand = cards(104);
        state.players.get(1).hand = cards(55, 65);

        rules.applyAction(state, 1, select("C104"));

        assertThat(state.rows.get(0).cards).extracting(card -> card.value).containsExactly(10, 20, 30, 54);
        assertThat(state.rows.get(1).cards).extracting(card -> card.value).containsExactly(60, 65);
    }

    private SixNimmtRules.State controlledState(int playerCount) {
        SixNimmtRules.State state = new SixNimmtRules.State();
        state.game = "SIX_NIMMT";
        state.variantCode = "BASE";
        state.variantName = "Base";
        state.playerCount = playerCount;
        state.roundNo = 1;
        state.turnNo = 1;
        state.phase = "SELECTING";
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            SixNimmtRules.PlayerState player = new SixNimmtRules.PlayerState();
            player.seatNo = seatNo;
            state.players.add(player);
        }
        return state;
    }

    private SixNimmtRules.PlayerState player(SixNimmtRules.State state, int seatNo) {
        return state.players.stream().filter(player -> player.seatNo == seatNo).findFirst().orElseThrow();
    }

    private void setRows(SixNimmtRules.State state, SixNimmtRules.Row... rows) {
        state.rows = new ArrayList<>(List.of(rows));
        for (int i = 0; i < state.rows.size(); i++) {
            state.rows.get(i).index = i;
        }
    }

    private SixNimmtRules.Row row(int... values) {
        SixNimmtRules.Row row = new SixNimmtRules.Row();
        row.cards = cards(values);
        return row;
    }

    private ArrayList<SixNimmtRules.Card> cards(int... values) {
        ArrayList<SixNimmtRules.Card> cards = new ArrayList<>();
        for (int value : values) {
            cards.add(card(value));
        }
        return cards;
    }

    private SixNimmtRules.Card card(int value) {
        SixNimmtRules.Card card = new SixNimmtRules.Card();
        card.id = "C" + value;
        card.value = value;
        card.bulls = new SixNimmtRules().bulls(value);
        return card;
    }

    private SixNimmtRules.Event event(int eventNo) {
        SixNimmtRules.Event event = new SixNimmtRules.Event();
        event.eventNo = eventNo;
        event.eventType = "TEST";
        return event;
    }

    private int lowestPenaltyRowIndex(SixNimmtRules.State state) {
        int bestIndex = 0;
        int bestPenalty = Integer.MAX_VALUE;
        for (int i = 0; i < state.rows.size(); i++) {
            int penalty = state.rows.get(i).cards.stream().mapToInt(card -> card.bulls).sum();
            if (penalty < bestPenalty) {
                bestPenalty = penalty;
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    private void assertEventNumbersStable(SixNimmtRules.State state) {
        List<Integer> eventNos = state.events.stream()
                .map(event -> event.eventNo)
                .collect(Collectors.toList());
        assertThat(eventNos).isSorted();
        assertThat(eventNos).doesNotHaveDuplicates();
    }

    private TabletopGameRoomDto.ActionRequest select(String cardId) {
        return select(cardId, null);
    }

    private TabletopGameRoomDto.ActionRequest select(String cardId, Integer rowIndex) {
        return new TabletopGameRoomDto.ActionRequest(
                "SELECT_CARD", null, rowIndex, null, null, null, null, List.of(cardId),
                null, null, null, null, null, null, null, null, null, null
        );
    }

    private TabletopGameRoomDto.ActionRequest chooseRow(int rowIndex) {
        return new TabletopGameRoomDto.ActionRequest(
                "CHOOSE_ROW", null, rowIndex, null, null, null, null, null,
                null, null, null, null, null, null, null, null, null, null
        );
    }
}
