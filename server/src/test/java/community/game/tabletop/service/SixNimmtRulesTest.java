package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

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
    void selectedCompatibleRowIsUsedWhenMultipleRowsCanAcceptTheCard() {
        SixNimmtRules rules = new SixNimmtRules();
        SixNimmtRules.State state = controlledState(2);
        setRows(state, row(10), row(20), row(30), row(80));
        state.players.get(0).hand = cards(25, 26);
        state.players.get(1).hand = cards(90, 91);

        rules.applyAction(state, 1, select("C25", 0));
        rules.applyAction(state, 2, select("C90"));

        assertThat(state.phase).isEqualTo("SELECTING");
        assertThat(state.rows.get(0).cards).extracting(card -> card.value).containsExactly(10, 25);
        assertThat(state.rows.get(1).cards).extracting(card -> card.value).containsExactly(20);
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
