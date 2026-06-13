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

    @Test
    void botFoldsWeakHoldemHandWhenPotOddsAreBad() {
        PokerRules.State state = holdemDecisionState("RIVER", 120, 90, 0, 100);
        PokerRules.PlayerState bot = state.players.get(1);
        bot.holeCards = List.of(card(2, "CLUBS"), card(7, "DIAMONDS"));
        state.communityCards = List.of(
                card(14, "SPADES"),
                card(13, "HEARTS"),
                card(10, "DIAMONDS"),
                card(8, "CLUBS"),
                card(3, "SPADES")
        );

        assertThat(rules.chooseBotAction(state, bot)).isEqualTo("FOLD");
    }

    @Test
    void botRaisesPremiumHoldemHandInsteadOfOnlyCalling() {
        PokerRules.State state = holdemDecisionState("PREFLOP", 6, 4, 0, 196);
        PokerRules.PlayerState bot = state.players.get(1);
        bot.holeCards = List.of(card(14, "CLUBS"), card(14, "DIAMONDS"));

        assertThat(rules.chooseBotAction(state, bot)).isEqualTo("RAISE");
    }

    @Test
    void botRaisesStrongFiveCardDrawHandAndFoldsNoPairUnderPressure() {
        PokerRules.State strong = drawDecisionState(20, 4, 0, 196);
        PokerRules.PlayerState strongBot = strong.players.get(1);
        strongBot.holeCards = List.of(
                card(10, "CLUBS"),
                card(10, "DIAMONDS"),
                card(10, "SPADES"),
                card(4, "HEARTS"),
                card(4, "CLUBS")
        );

        PokerRules.State weak = drawDecisionState(80, 60, 0, 100);
        PokerRules.PlayerState weakBot = weak.players.get(1);
        weakBot.holeCards = List.of(
                card(2, "CLUBS"),
                card(7, "DIAMONDS"),
                card(9, "SPADES"),
                card(11, "HEARTS"),
                card(13, "CLUBS")
        );

        assertThat(rules.chooseBotAction(strong, strongBot)).isEqualTo("RAISE");
        assertThat(rules.chooseBotAction(weak, weakBot)).isEqualTo("FOLD");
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

    private PokerRules.State holdemDecisionState(String phase, int pot, int currentBet, int botCurrentBet, int botChips) {
        PokerRules.State state = new PokerRules.State();
        state.mode = "TEXAS_HOLDEM";
        state.variantCode = "TEXAS_HOLDEM";
        state.phase = phase;
        state.handNo = 7;
        state.bigBlind = 4;
        state.pot = pot;
        state.currentBet = currentBet;
        state.activeSeatNo = 2;
        state.players = List.of(humanPlayer(), botPlayer(botCurrentBet, botChips));
        return state;
    }

    private PokerRules.State drawDecisionState(int pot, int currentBet, int botCurrentBet, int botChips) {
        PokerRules.State state = new PokerRules.State();
        state.mode = "FIVE_CARD_DRAW";
        state.variantCode = "FIVE_CARD_DRAW";
        state.phase = "FINAL_BET";
        state.handNo = 8;
        state.bigBlind = 4;
        state.pot = pot;
        state.currentBet = currentBet;
        state.activeSeatNo = 2;
        state.players = List.of(humanPlayer(), botPlayer(botCurrentBet, botChips));
        return state;
    }

    private PokerRules.PlayerState humanPlayer() {
        PokerRules.PlayerState player = new PokerRules.PlayerState();
        player.seatNo = 1;
        player.name = "Human";
        player.chips = 200;
        player.holeCards = List.of(card(5, "SPADES"), card(6, "HEARTS"));
        return player;
    }

    private PokerRules.PlayerState botPlayer(int currentBet, int chips) {
        PokerRules.PlayerState player = new PokerRules.PlayerState();
        player.seatNo = 2;
        player.name = "Bot";
        player.bot = true;
        player.chips = chips;
        player.currentBet = currentBet;
        return player;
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
