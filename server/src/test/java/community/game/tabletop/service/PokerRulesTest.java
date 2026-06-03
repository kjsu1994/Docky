package community.game.tabletop.service;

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
}
