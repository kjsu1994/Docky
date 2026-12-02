package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DalmutiRulesTest {

    private final DalmutiRules rules = new DalmutiRules();

    @Test
    void jesterTakesRankWhenPlayedWithANormalSet() {
        DalmutiRules.State state = playingState();
        player(state, 1).hand = cards(card("A", 9, false), card("J", 13, true), card("KEEP", 12, false));
        state.currentTrick = trick(2, 10, 2);
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, action("PLAY", List.of("A", "J")));

        assertThat(state.currentTrick.rank).isEqualTo(9);
        assertThat(state.currentTrick.count).isEqualTo(2);
        assertThat(player(state, 1).hand).extracting(card -> card.id).containsExactly("KEEP");
    }

    @Test
    void jesterOnlySetCanLeadAsTheLowestRank() {
        DalmutiRules.State state = playingState();
        player(state, 1).hand = cards(card("J1", 13, true), card("J2", 13, true));
        state.currentTrick = null;
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, action("PLAY", List.of("J1", "J2")));

        assertThat(state.currentTrick.rank).isEqualTo(13);
        assertThat(state.currentTrick.count).isEqualTo(2);
        assertThat(state.currentTrick.rankName).isEqualTo("광대");
    }

    @Test
    void jesterOnlySetCannotBeatAnExistingNormalSet() {
        DalmutiRules.State state = playingState();
        player(state, 1).hand = cards(card("J1", 13, true), card("J2", 13, true));
        state.currentTrick = trick(2, 12, 2);
        state.activeSeatNo = 1;

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("PLAY", List.of("J1", "J2"))));
        assertThat(player(state, 1).hand).extracting(card -> card.id).containsExactly("J1", "J2");
        assertThat(state.currentTrick.rank).isEqualTo(12);
    }

    @Test
    void duplicatePlayCardIdsAreRejectedWithoutChangingTheHand() {
        DalmutiRules.State state = playingState();
        player(state, 1).hand = cards(card("A", 9, false), card("KEEP", 12, false));
        state.activeSeatNo = 1;

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("PLAY", List.of("A", "A"))));

        assertThat(player(state, 1).hand).extracting(card -> card.id).containsExactly("A", "KEEP");
        assertThat(state.currentTrick).isNull();
    }

    @Test
    void playedSetMustBeatPreviousRankWithSameCount() {
        DalmutiRules.State state = playingState();
        player(state, 1).hand = cards(card("A", 6, false), card("KEEP", 12, false));
        state.currentTrick = trick(2, 5, 1);
        state.activeSeatNo = 1;

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("PLAY", List.of("A"))));

        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.currentTrick.rank).isEqualTo(5);
        assertThat(state.currentTrick.count).isEqualTo(1);
        assertThat(player(state, 1).hand).extracting(card -> card.id).containsExactly("A", "KEEP");
        assertThat(state.playPile).isEmpty();
        assertThat(state.consecutivePassSeatNos).isEmpty();
        assertThat(state.events).isEmpty();
    }

    @Test
    void consecutivePassesClearTheCurrentTrick() {
        DalmutiRules.State state = playingState();
        state.currentTrick = trick(1, 8, 1);
        state.leadSeatNo = 1;
        state.activeSeatNo = 2;

        rules.applyAction(state, 2, action("PASS", null));
        rules.applyAction(state, 3, action("PASS", null));
        rules.applyAction(state, 4, action("PASS", null));

        assertThat(state.currentTrick).isNull();
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.consecutivePassSeatNos).isEmpty();
    }

    @Test
    void rejectedPassWithoutCurrentTrickDoesNotAdvanceTurnOrAddEvent() {
        DalmutiRules.State state = playingState();
        state.currentTrick = null;
        state.activeSeatNo = 1;

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("PASS", null)));

        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.currentTrick).isNull();
        assertThat(state.consecutivePassSeatNos).isEmpty();
        assertThat(state.events).isEmpty();
    }

    @Test
    void leadWhoGoesOutRequiresAllRemainingPlayersToPassBeforeNextLead() {
        DalmutiRules.State state = playingState();
        player(state, 1).hand = cards(card("A", 9, false));
        player(state, 2).hand = cards(card("B", 10, false));
        player(state, 3).hand = cards(card("C", 10, false));
        player(state, 4).hand = cards(card("D", 10, false));
        state.activeSeatNo = 1;
        state.leadSeatNo = 1;

        rules.applyAction(state, 1, action("PLAY", List.of("A")));
        rules.applyAction(state, 2, action("PASS", null));
        rules.applyAction(state, 3, action("PASS", null));

        assertThat(state.currentTrick).isNotNull();
        assertThat(state.activeSeatNo).isEqualTo(4);

        rules.applyAction(state, 4, action("PASS", null));

        assertThat(state.currentTrick).isNull();
        assertThat(state.activeSeatNo).isEqualTo(2);
        assertThat(state.leadSeatNo).isEqualTo(2);
    }

    @Test
    void taxReturnAppliesPeonBestCardsAndDalmutiSelectedCards() {
        DalmutiRules.State state = playingState();
        state.phase = "TAX_RETURN";
        player(state, 1).hand = cards(card("D1", 10, false), card("D2", 11, false), card("D3", 12, false));
        player(state, 4).hand = cards(card("P1", 1, false), card("P2", 2, false), card("P3", 12, false));
        DalmutiRules.TaxExchange exchange = new DalmutiRules.TaxExchange();
        exchange.dalmutiSeatNo = 1;
        exchange.peonSeatNo = 4;
        exchange.count = 2;
        exchange.peonCardIds = List.of("P1", "P2");
        state.taxExchanges.add(exchange);

        rules.applyAction(state, 1, action("RETURN_TAX", List.of("D2", "D3")));

        assertThat(state.phase).isEqualTo("PLAYING");
        assertThat(player(state, 1).hand).extracting(card -> card.id).containsExactly("P1", "P2", "D1");
        assertThat(player(state, 4).hand).extracting(card -> card.id).containsExactly("D2", "D3", "P3");
    }

    @Test
    void duplicateTaxReturnCardIdsAreRejectedWithoutCompletingTheExchange() {
        DalmutiRules.State state = playingState();
        state.phase = "TAX_RETURN";
        player(state, 1).hand = cards(card("D1", 10, false), card("D2", 11, false), card("D3", 12, false));
        player(state, 4).hand = cards(card("P1", 1, false), card("P2", 2, false), card("P3", 12, false));
        DalmutiRules.TaxExchange exchange = new DalmutiRules.TaxExchange();
        exchange.dalmutiSeatNo = 1;
        exchange.peonSeatNo = 4;
        exchange.count = 2;
        exchange.peonCardIds = List.of("P1", "P2");
        state.taxExchanges.add(exchange);

        assertThrows(BusinessLogicException.class, () -> rules.applyAction(state, 1, action("RETURN_TAX", List.of("D2", "D2"))));

        assertThat(state.phase).isEqualTo("TAX_RETURN");
        assertThat(exchange.completed).isFalse();
        assertThat(player(state, 1).hand).extracting(card -> card.id).containsExactly("D1", "D2", "D3");
        assertThat(player(state, 4).hand).extracting(card -> card.id).containsExactly("P1", "P2", "P3");
    }

    @Test
    void taxReturnWaitsForBothDalmutiPlayersBeforeApplyingExchanges() {
        DalmutiRules.State state = playingState();
        state.phase = "TAX_RETURN";
        player(state, 1).hand = cards(card("GD1", 9, false), card("GD2", 10, false), card("GD3", 11, false));
        player(state, 2).hand = cards(card("LD1", 8, false), card("LD2", 12, false));
        player(state, 3).hand = cards(card("LP1", 2, false), card("LP2", 12, false));
        player(state, 4).hand = cards(card("GP1", 1, false), card("GP2", 3, false), card("GP3", 12, false));
        DalmutiRules.TaxExchange greaterExchange = taxExchange(1, 4, 2, "GP1", "GP2");
        DalmutiRules.TaxExchange lesserExchange = taxExchange(2, 3, 1, "LP1");
        state.taxExchanges.add(greaterExchange);
        state.taxExchanges.add(lesserExchange);

        rules.applyAction(state, 1, action("RETURN_TAX", List.of("GD2", "GD3")));

        assertThat(state.phase).isEqualTo("TAX_RETURN");
        assertThat(greaterExchange.completed).isTrue();
        assertThat(lesserExchange.completed).isFalse();
        assertThat(player(state, 1).hand).extracting(card -> card.id).containsExactly("GD1", "GD2", "GD3");
        assertThat(state.events).extracting(event -> event.eventType).doesNotContain("TAX_APPLIED");

        rules.applyAction(state, 2, action("RETURN_TAX", List.of("LD2")));

        assertThat(state.phase).isEqualTo("PLAYING");
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(player(state, 1).hand).extracting(card -> card.id).containsExactly("GP1", "GP2", "GD1");
        assertThat(player(state, 2).hand).extracting(card -> card.id).containsExactly("LP1", "LD1");
        assertThat(player(state, 3).hand).extracting(card -> card.id).containsExactly("LD2", "LP2");
        assertThat(player(state, 4).hand).extracting(card -> card.id).containsExactly("GD2", "GD3", "GP3");
        assertThat(state.events).extracting(event -> event.eventType).contains("RETURN_TAX", "TAX_APPLIED");
    }

    @Test
    void nextRoundUsesPreviousOutOrderForRolesAndTurnOrder() {
        DalmutiRules.State previous = playingState();
        previous.phase = "FINISHED";
        previous.roundNo = 2;
        previous.outSeatNos = new java.util.ArrayList<>(List.of(3, 1, 4, 2));
        player(previous, 1).score = 5;
        player(previous, 2).score = 1;
        player(previous, 3).score = 8;
        player(previous, 4).score = 3;

        DalmutiRules.State next = rules.nextRound(previous, 4);

        assertThat(next.roundNo).isEqualTo(3);
        assertThat(next.turnOrderSeatNos).containsExactly(3, 1, 4, 2);
        assertThat(next.activeSeatNo).isEqualTo(3);
        assertThat(player(next, 3).role).isEqualTo("GREATER_DALMUTI");
        assertThat(player(next, 1).role).isEqualTo("LESSER_DALMUTI");
        assertThat(player(next, 4).role).isEqualTo("LESSER_PEON");
        assertThat(player(next, 2).role).isEqualTo("GREATER_PEON");
        assertThat(player(next, 3).score).isEqualTo(8);
        assertThat(next.players).flatExtracting(player -> player.hand).hasSize(80);
    }

    @Test
    void strippedDeckRemovesPeasantsForFivePlayers() {
        DalmutiRules.State state = rules.newGame(TabletopGameVariant.DALMUTI_STRIPPED_DECK, 5);

        assertThat(state.variantCode).isEqualTo("STRIPPED_DECK");
        assertThat(state.strippedDeckRule).isTrue();
        assertThat(state.removedRanks).containsExactly(12);
        assertThat(state.players)
                .flatExtracting(player -> player.hand)
                .hasSize(68)
                .noneMatch(card -> card.rank == 12);
    }

    @Test
    void strippedDeckRemovesPeasantsAndStonecuttersForFourPlayers() {
        DalmutiRules.State state = rules.newGame(TabletopGameVariant.DALMUTI_STRIPPED_DECK, 4);

        assertThat(state.strippedDeckRule).isTrue();
        assertThat(state.removedRanks).containsExactly(11, 12);
        assertThat(state.players)
                .flatExtracting(player -> player.hand)
                .hasSize(57)
                .noneMatch(card -> card.rank == 11 || card.rank == 12);
    }

    @Test
    void firstDealRevolutionVariantStartsFirstHandWithoutTax() {
        DalmutiRules.State state = rules.newGame(TabletopGameVariant.DALMUTI_FIRST_DEAL_REVOLUTION, 4);

        assertThat(state.variantCode).isEqualTo("FIRST_DEAL_REVOLUTION");
        assertThat(state.firstDealRevolutionRule).isTrue();
        assertThat(state.revolutionDeclared).isTrue();
        assertThat(state.taxExchanges).isEmpty();
        assertThat(state.events).extracting(event -> event.eventType).contains("AUTO_REVOLUTION");
        assertThat(state.phase).isIn("PLAYING", "REVOLUTION_DECISION");
    }

    @Test
    void firstDealGreaterPeonDeclineStillSkipsTax() {
        DalmutiRules.State state = playingState();
        state.variantCode = "FIRST_DEAL_REVOLUTION";
        state.firstDealRevolutionRule = true;
        state.phase = "REVOLUTION_DECISION";
        state.revolutionDeclared = true;
        state.revolutionEligibleSeatNos = new java.util.ArrayList<>(List.of(4));

        rules.applyAction(state, 4, action("SKIP_REVOLUTION", null));

        assertThat(state.phase).isEqualTo("PLAYING");
        assertThat(state.taxExchanges).isEmpty();
        assertThat(state.activeSeatNo).isEqualTo(1);
    }

    @Test
    void nextRoundKeepsRequestedStrippedDeckVariant() {
        DalmutiRules.State previous = playingState();
        previous.phase = "FINISHED";
        previous.roundNo = 4;
        previous.outSeatNos = new java.util.ArrayList<>(List.of(3, 1, 4, 2));

        DalmutiRules.State next = rules.nextRound(previous, 4, TabletopGameVariant.DALMUTI_STRIPPED_DECK);

        assertThat(next.roundNo).isEqualTo(5);
        assertThat(next.turnOrderSeatNos).containsExactly(3, 1, 4, 2);
        assertThat(next.variantCode).isEqualTo("STRIPPED_DECK");
        assertThat(next.strippedDeckRule).isTrue();
        assertThat(next.removedRanks).containsExactly(11, 12);
        assertThat(next.players)
                .flatExtracting(player -> player.hand)
                .hasSize(57)
                .noneMatch(card -> card.rank == 11 || card.rank == 12);
    }

    @Test
    void greaterRevolutionReversesTheCurrentTurnOrderAndRoles() {
        DalmutiRules.State state = playingState();
        state.turnOrderSeatNos = new java.util.ArrayList<>(List.of(2, 4, 1, 3));
        player(state, 2).role = "GREATER_DALMUTI";
        player(state, 4).role = "LESSER_DALMUTI";
        player(state, 1).role = "LESSER_PEON";
        player(state, 3).role = "GREATER_PEON";
        state.phase = "REVOLUTION_DECISION";
        state.revolutionEligibleSeatNos = new java.util.ArrayList<>(List.of(3));

        rules.applyAction(state, 3, action("DECLARE_REVOLUTION", null));

        assertThat(state.greaterRevolution).isTrue();
        assertThat(state.turnOrderSeatNos).containsExactly(3, 1, 4, 2);
        assertThat(state.activeSeatNo).isEqualTo(3);
        assertThat(player(state, 3).role).isEqualTo("GREATER_DALMUTI");
        assertThat(player(state, 2).role).isEqualTo("GREATER_PEON");
    }

    @Test
    void lastRemainingPlayerGetsNoScoreForTheHand() {
        DalmutiRules.State state = playingState();
        state.outSeatNos = new java.util.ArrayList<>(List.of(2, 3));
        player(state, 2).outOrder = 1;
        player(state, 2).hand.clear();
        player(state, 3).outOrder = 2;
        player(state, 3).hand.clear();
        player(state, 1).hand = cards(card("A", 9, false));
        player(state, 4).hand = cards(card("B", 10, false));
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, action("PLAY", List.of("A")));

        assertThat(state.phase).isEqualTo("FINISHED");
        assertThat(player(state, 1).score).isEqualTo(1);
        assertThat(player(state, 1).roundScore).isEqualTo(1);
        assertThat(player(state, 4).score).isZero();
        assertThat(player(state, 4).roundScore).isZero();
        assertThat(state.outSeatNos).containsExactly(2, 3, 1, 4);
        assertThat(player(state, 4).nextRole).isEqualTo("GREATER_PEON");
    }

    @Test
    void roundScoreTracksOnlyPointsGainedThisHand() {
        DalmutiRules.State state = playingState();
        state.outSeatNos = new java.util.ArrayList<>(List.of(2));
        player(state, 2).outOrder = 1;
        player(state, 2).hand.clear();
        player(state, 1).score = 4;
        player(state, 1).hand = cards(card("A", 9, false));
        player(state, 3).hand = cards(card("C", 10, false));
        player(state, 4).hand = cards(card("D", 11, false));
        state.activeSeatNo = 1;

        rules.applyAction(state, 1, action("PLAY", List.of("A")));

        assertThat(player(state, 1).roundScore).isEqualTo(2);
        assertThat(player(state, 1).score).isEqualTo(6);
        assertThat(state.phase).isEqualTo("PLAYING");
    }

    @Test
    void botSeatsPlayRespondingCardsAndStopAtTheNextHumanDecision() {
        DalmutiRules.State state = playingState();
        state.botSeatNos = new java.util.ArrayList<>(List.of(2, 3, 4));
        player(state, 1).hand = cards(card("H1", 12, false), card("H2", 12, false));
        player(state, 2).hand = cards(card("B1", 11, false));
        player(state, 3).hand = cards(card("C1", 12, false));
        player(state, 4).hand = cards(card("D1", 12, false));

        rules.applyAction(state, 1, action("PLAY", List.of("H1")));

        assertThat(state.phase).isEqualTo("PLAYING");
        assertThat(state.activeSeatNo).isEqualTo(1);
        assertThat(state.currentTrick.seatNo).isEqualTo(2);
        assertThat(player(state, 2).outOrder).isEqualTo(1);
        assertThat(state.events).extracting(event -> event.eventType).contains("PLAY", "PASS", "OUT");
    }

    @Test
    void botLeadPreservesJesterInsteadOfInflatingNonFinishingSet() {
        DalmutiRules.State state = playingState();
        state.botSeatNos = new java.util.ArrayList<>(List.of(2));
        state.currentTrick = null;
        state.activeSeatNo = 2;
        state.leadSeatNo = 2;
        player(state, 2).hand = cards(
                card("T1", 10, false),
                card("T2", 10, false),
                card("T3", 10, false),
                card("J1", 13, true),
                card("S1", 6, false),
                card("S2", 7, false),
                card("S3", 8, false));

        rules.playBots(state);

        assertThat(state.currentTrick.seatNo).isEqualTo(2);
        assertThat(state.currentTrick.rank).isEqualTo(10);
        assertThat(state.currentTrick.count).isEqualTo(3);
        assertThat(state.currentTrick.cardIds).containsExactly("T1", "T2", "T3");
        assertThat(player(state, 2).hand).extracting(card -> card.id).contains("J1");
    }

    @Test
    void botResponseUsesLooseStrongCardBeforeBreakingTriple() {
        DalmutiRules.State state = playingState();
        state.botSeatNos = new java.util.ArrayList<>(List.of(2));
        state.currentTrick = trick(1, 12, 1);
        state.activeSeatNo = 2;
        state.leadSeatNo = 1;
        player(state, 2).hand = cards(
                card("T1", 10, false),
                card("T2", 10, false),
                card("T3", 10, false),
                card("S1", 5, false));

        rules.playBots(state);

        assertThat(state.currentTrick.seatNo).isEqualTo(2);
        assertThat(state.currentTrick.rank).isEqualTo(5);
        assertThat(state.currentTrick.count).isEqualTo(1);
        assertThat(state.currentTrick.cardIds).containsExactly("S1");
        assertThat(player(state, 2).hand).extracting(card -> card.id).containsExactly("T1", "T2", "T3");
    }

    @Test
    void botDalmutiReturnsTaxAfterTheHumanTaxReturn() {
        DalmutiRules.State state = playingState();
        state.botSeatNos = new java.util.ArrayList<>(List.of(2, 3, 4));
        state.phase = "TAX_RETURN";
        player(state, 1).hand = cards(card("D1", 10, false), card("D2", 12, false));
        player(state, 2).hand = cards(card("LD1", 9, false), card("LD2", 12, false));
        player(state, 3).hand = cards(card("LP1", 1, false), card("LP2", 12, false));
        player(state, 4).hand = cards(card("GP1", 1, false), card("GP2", 12, false));
        state.taxExchanges.clear();
        state.taxExchanges.add(taxExchange(1, 4, 1, "GP1"));
        state.taxExchanges.add(taxExchange(2, 3, 1, "LP1"));

        rules.applyAction(state, 1, action("RETURN_TAX", List.of("D2")));

        assertThat(state.phase).isEqualTo("PLAYING");
        assertThat(state.taxExchanges).allSatisfy(exchange -> assertThat(exchange.completed).isTrue());
        assertThat(player(state, 2).hand).extracting(card -> card.id).containsExactly("LP1", "LD1");
        assertThat(player(state, 3).hand).extracting(card -> card.id).containsExactly("LD2", "LP2");
    }

    private DalmutiRules.State playingState() {
        DalmutiRules.State state = new DalmutiRules.State();
        state.game = "DALMUTI";
        state.playerCount = 4;
        state.roundNo = 1;
        state.phase = "PLAYING";
        state.activeSeatNo = 1;
        state.leadSeatNo = 1;
        state.turnOrderSeatNos = new java.util.ArrayList<>(List.of(1, 2, 3, 4));
        for (int seatNo = 1; seatNo <= 4; seatNo++) {
            DalmutiRules.PlayerState player = new DalmutiRules.PlayerState();
            player.seatNo = seatNo;
            player.role = seatNo == 1 ? "GREATER_DALMUTI" : seatNo == 2 ? "LESSER_DALMUTI" : seatNo == 3 ? "LESSER_PEON" : "GREATER_PEON";
            player.hand = cards(card("S" + seatNo, 12, false), card("X" + seatNo, 11, false));
            state.players.add(player);
        }
        return state;
    }

    private DalmutiRules.PlayerState player(DalmutiRules.State state, int seatNo) {
        return state.players.stream().filter(player -> player.seatNo == seatNo).findFirst().orElseThrow();
    }

    private DalmutiRules.PlayedSet trick(int seatNo, int rank, int count) {
        DalmutiRules.PlayedSet trick = new DalmutiRules.PlayedSet();
        trick.seatNo = seatNo;
        trick.rank = rank;
        trick.rankName = "기준";
        trick.count = count;
        return trick;
    }

    private DalmutiRules.TaxExchange taxExchange(int dalmutiSeatNo, int peonSeatNo, int count, String... peonCardIds) {
        DalmutiRules.TaxExchange exchange = new DalmutiRules.TaxExchange();
        exchange.dalmutiSeatNo = dalmutiSeatNo;
        exchange.peonSeatNo = peonSeatNo;
        exchange.count = count;
        exchange.peonCardIds = new java.util.ArrayList<>(List.of(peonCardIds));
        return exchange;
    }

    private List<DalmutiRules.Card> cards(DalmutiRules.Card... cards) {
        return new java.util.ArrayList<>(java.util.Arrays.asList(cards));
    }

    private DalmutiRules.Card card(String id, int rank, boolean jester) {
        DalmutiRules.Card card = new DalmutiRules.Card();
        card.id = id;
        card.rank = rank;
        card.name = jester ? "광대" : "계급 " + rank;
        card.jester = jester;
        return card;
    }

    private TabletopGameRoomDto.ActionRequest action(String actionType, List<String> cardIds) {
        return new TabletopGameRoomDto.ActionRequest(actionType, null, null, null, null, null, null, cardIds, null, null, null, null, null, null, null, null, null, null);
    }
}
