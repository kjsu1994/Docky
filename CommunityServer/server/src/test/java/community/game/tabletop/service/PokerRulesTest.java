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
        assertThat(state.players)
                .filteredOn(player -> player.bot)
                .extracting(player -> player.name)
                .containsExactly("AI Mina", "AI Rook", "AI Sia");
        assertThat(state.botProfiles)
                .extracting(profile -> profile.name)
                .containsExactly("AI Mina", "AI Rook", "AI Sia");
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
    void requestedBotCountControlsSoloTableSize() {
        PokerRules.State state = rules.newGame(TabletopGameVariant.POKER_BASE, 1, 1);

        assertThat(state.playerCount).isEqualTo(2);
        assertThat(state.humanCount).isEqualTo(1);
        assertThat(state.players).hasSize(2);
        assertThat(state.players).filteredOn(player -> player.bot).hasSize(1);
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

    @Test
    void botCallsStrongHoldemDrawWhenPotOddsArePlayable() {
        PokerRules.State state = holdemDecisionState("FLOP", 100, 20, 0, 180);
        PokerRules.PlayerState bot = state.players.get(1);
        bot.holeCards = List.of(card(14, "HEARTS"), card(13, "HEARTS"));
        state.communityCards = List.of(
                card(2, "HEARTS"),
                card(7, "HEARTS"),
                card(12, "SPADES")
        );

        assertThat(rules.chooseBotAction(state, bot)).isEqualTo("CALL");
    }

    @Test
    void botDrawKeepsOpenEndedStraightDraw() {
        PokerRules.State state = new PokerRules.State();
        state.mode = "FIVE_CARD_DRAW";
        state.variantCode = "FIVE_CARD_DRAW";
        state.phase = "DRAW";
        state.maxDrawCards = 3;
        state.bigBlind = 4;
        state.dealerSeatNo = 2;
        state.activeSeatNo = 1;
        state.deck = new java.util.ArrayList<>(List.of(card(14, "SPADES"), card(3, "CLUBS")));
        PokerRules.PlayerState human = humanPlayer();
        PokerRules.PlayerState bot = botPlayer(0, 200);
        bot.holeCards = new java.util.ArrayList<>(List.of(
                card(5, "CLUBS"),
                card(6, "DIAMONDS"),
                card(7, "SPADES"),
                card(8, "HEARTS"),
                card(13, "CLUBS")
        ));
        state.players = List.of(human, bot);

        rules.applyAction(state, 1, action("STAND_PAT"));

        assertThat(bot.drawDone).isTrue();
        assertThat(bot.drawCount).isEqualTo(1);
        assertThat(bot.holeCards).extracting(card -> card.value)
                .contains(5, 6, 7, 8)
                .doesNotContain(13);
    }

    @Test
    void botCapsExcessiveReRaisesOnSameStreet() {
        PokerRules.State state = holdemDecisionState("FLOP", 40, 12, 0, 180);
        state.streetRaiseCount = 3;
        PokerRules.PlayerState bot = state.players.get(1);
        bot.holeCards = List.of(card(14, "SPADES"), card(14, "HEARTS"));
        state.communityCards = List.of(
                card(14, "DIAMONDS"),
                card(7, "CLUBS"),
                card(2, "SPADES")
        );

        assertThat(rules.chooseBotAction(state, bot)).isEqualTo("CALL");
    }

    @Test
    void shortStackBotShovesAllInWithStrongHand() {
        PokerRules.State state = holdemDecisionState("PREFLOP", 12, 4, 0, 14);
        PokerRules.PlayerState bot = state.players.get(1);
        bot.holeCards = List.of(card(14, "SPADES"), card(14, "CLUBS"));

        assertThat(rules.chooseBotAction(state, bot)).isEqualTo("ALL_IN");
    }

    @Test
    void fiveCardDrawBotRespectsOpponentStandPat() {
        PokerRules.State state = drawDecisionState(40, 20, 0, 160);
        PokerRules.PlayerState human = state.players.get(0);
        human.drawDone = true;
        human.drawCount = 0; // 상대가 교체 없이 유지(강패 시사)
        PokerRules.PlayerState bot = state.players.get(1);
        bot.holeCards = List.of(
                card(6, "CLUBS"),
                card(6, "DIAMONDS"),
                card(9, "SPADES"),
                card(11, "HEARTS"),
                card(2, "CLUBS")
        );

        assertThat(rules.chooseBotAction(state, bot)).isEqualTo("FOLD");
    }

    @Test
    void showdownPopulatesWinningCardIdsAndPlayerLastAction() {
        PokerRules.State state = new PokerRules.State();
        state.game = "POKER";
        state.mode = "TEXAS_HOLDEM";
        state.variantCode = "BASE";
        state.phase = "RIVER";
        state.handNo = 1;
        state.maxHands = 10;
        state.bigBlind = 4;
        state.pot = 40;
        state.currentBet = 4;
        state.activeSeatNo = 1;
        PokerRules.PlayerState p1 = humanPlayer();
        p1.chips = 180;
        p1.handContribution = 20;
        p1.currentBet = 0;
        p1.holeCards = new java.util.ArrayList<>(List.of(card(14, "SPADES"), card(13, "SPADES")));
        PokerRules.PlayerState p2 = botPlayer(4, 180);
        p2.handContribution = 20;
        p2.holeCards = new java.util.ArrayList<>(List.of(card(2, "CLUBS"), card(3, "DIAMONDS")));
        state.players = new java.util.ArrayList<>(List.of(p1, p2));
        state.actedSeatNos = new java.util.ArrayList<>(List.of(2));
        state.communityCards = new java.util.ArrayList<>(List.of(
                card(12, "SPADES"),
                card(11, "SPADES"),
                card(10, "SPADES"),
                card(4, "HEARTS"),
                card(7, "CLUBS")
        ));

        rules.applyAction(state, 1, action("CALL"));

        assertThat(state.phase).isEqualTo("HAND_FINISHED");
        assertThat(state.winningCardIds).containsExactlyInAnyOrder(
                "A-SPADES", "K-SPADES", "Q-SPADES", "J-SPADES", "10-SPADES"
        );
        assertThat(p1.lastAction).isEqualTo("CALL");
        PokerRules.State sanitized = rules.sanitize(state, 1);
        assertThat(sanitized.winningCardIds).hasSize(5);
        assertThat(sanitized.players.get(1).botStyle).isNotBlank();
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
