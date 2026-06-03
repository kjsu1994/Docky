package community.game.tabletop.service;

import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PokerRulesTest {

    private final PokerRules rules = new PokerRules();

    @Test
    void soloGameAddsAiBotsAndKeepsHoleCardsPrivate() {
        PokerRules.State state = rules.newGame(TabletopGameVariant.POKER_BASE, 1);

        assertThat(state.players).hasSize(4);
        assertThat(state.players).filteredOn(player -> player.bot).hasSize(3);
        assertThat(state.initialChips).isEqualTo(200);
        assertThat(state.smallBlind).isEqualTo(2);
        assertThat(state.bigBlind).isEqualTo(4);
        assertThat(state.communityCards).isEmpty();

        PokerRules.State viewerState = rules.sanitize(state, 1);

        assertThat(viewerState.players.get(0).holeCards).hasSize(2);
        assertThat(viewerState.players.get(1).holeCards).isEmpty();
        assertThat(viewerState.players.get(1).holeCardCount).isEqualTo(2);
    }

    @Test
    void evaluatesBestTexasHoldemHandFromSevenCards() {
        PokerRules.HandValue value = rules.bestHand(List.of(
                card(14, "SPADES"),
                card(13, "SPADES"),
                card(12, "SPADES"),
                card(11, "SPADES"),
                card(10, "SPADES"),
                card(2, "HEARTS"),
                card(2, "CLUBS")
        ));

        assertThat(value.category).isEqualTo(8);
        assertThat(value.label).isEqualTo("스트레이트 플러시");
        assertThat(value.ranks).containsExactly(14);
    }

    @Test
    void fiveCardDrawDealsFiveCardsPrivatelyAndSupportsDrawPhase() {
        PokerRules.State state = rules.newGame(TabletopGameVariant.POKER_FIVE_CARD_DRAW, 2);

        assertThat(state.mode).isEqualTo("FIVE_CARD_DRAW");
        assertThat(state.phase).isEqualTo("OPENING_BET");
        assertThat(state.communityCards).isEmpty();
        assertThat(state.pot).isEqualTo(4);
        assertThat(state.players).allSatisfy(player -> assertThat(player.holeCards).hasSize(5));

        PokerRules.State viewerState = rules.sanitize(state, 1);

        assertThat(viewerState.players.get(0).holeCards).hasSize(5);
        assertThat(viewerState.players.get(1).holeCards).isEmpty();
        assertThat(viewerState.players.get(1).holeCardCount).isEqualTo(5);

        rules.applyAction(state, state.activeSeatNo, action("CHECK"));
        rules.applyAction(state, state.activeSeatNo, action("CHECK"));

        assertThat(state.phase).isEqualTo("DRAW");
        PokerRules.PlayerState active = state.players.stream()
                .filter(player -> player.seatNo == state.activeSeatNo)
                .findFirst()
                .orElseThrow();
        List<String> discardIds = active.holeCards.stream().limit(2).map(card -> card.id).toList();
        int deckSizeBeforeDraw = state.deck.size();

        rules.applyAction(state, active.seatNo, action("DRAW_CARDS", discardIds));

        assertThat(active.holeCards).hasSize(5);
        assertThat(active.drawDone).isTrue();
        assertThat(active.drawCount).isEqualTo(2);
        assertThat(state.deck).hasSize(deckSizeBeforeDraw - 2);
    }

    private PokerRules.Card card(int value, String suit) {
        PokerRules.Card card = new PokerRules.Card();
        card.value = value;
        card.rank = value == 14 ? "A"
                : value == 13 ? "K"
                : value == 12 ? "Q"
                : value == 11 ? "J"
                : String.valueOf(value);
        card.suit = suit;
        card.id = card.rank + "-" + suit;
        return card;
    }

    private TabletopGameRoomDto.ActionRequest action(String actionType) {
        return action(actionType, null);
    }

    private TabletopGameRoomDto.ActionRequest action(String actionType, List<String> cardIds) {
        return new TabletopGameRoomDto.ActionRequest(
                actionType,
                null,
                null,
                null,
                null,
                null,
                null,
                cardIds,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }
}
