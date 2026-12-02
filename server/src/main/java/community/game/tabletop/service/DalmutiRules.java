package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.entity.TabletopGameVariant;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class DalmutiRules {
    private static final int JESTER_RANK = 13;
    private static final Map<Integer, String> RANK_NAMES = rankNames();

    public State newGame(int playerCount) {
        return newGame(TabletopGameVariant.DALMUTI_BASE, playerCount);
    }

    public State newGame(TabletopGameVariant variant, int playerCount) {
        TabletopGameVariant effectiveVariant = normalizeVariant(variant);
        validatePlayerCount(effectiveVariant, playerCount);
        State state = createRound(playerCount, initialTurnOrder(playerCount), 1, null, effectiveVariant);
        beginRound(state);
        return state;
    }

    public State newGame(TabletopGameVariant variant, int playerCount, List<Integer> botSeatNos) {
        State state = newGame(variant, playerCount);
        state.botSeatNos = sanitizedBotSeatNos(playerCount, botSeatNos);
        state.botProfiles = TabletopBotProfile.snapshotsFor("DALMUTI", state.botSeatNos);
        playBots(state);
        return state;
    }

    public State nextRound(State previousState, int playerCount) {
        return nextRound(previousState, playerCount, TabletopGameVariant.DALMUTI_BASE);
    }

    public State nextRound(State previousState, int playerCount, TabletopGameVariant variant) {
        TabletopGameVariant effectiveVariant = normalizeVariant(variant);
        validatePlayerCount(effectiveVariant, playerCount);
        if (previousState == null
                || !"FINISHED".equals(previousState.phase)
                || previousState.playerCount != playerCount
                || previousState.outSeatNos == null
                || previousState.outSeatNos.size() != playerCount
                || !hasAllSeatNos(previousState.outSeatNos, playerCount)) {
            return newGame(effectiveVariant, playerCount);
        }
        State state = createRound(playerCount, new ArrayList<>(previousState.outSeatNos), previousState.roundNo + 1, previousState, effectiveVariant);
        beginRound(state);
        return state;
    }

    public State nextRound(State previousState, int playerCount, TabletopGameVariant variant, List<Integer> botSeatNos) {
        State state = nextRound(previousState, playerCount, variant);
        state.botSeatNos = sanitizedBotSeatNos(playerCount, botSeatNos);
        state.botProfiles = TabletopBotProfile.snapshotsFor("DALMUTI", state.botSeatNos);
        playBots(state);
        return state;
    }

    private State createRound(int playerCount,
                              List<Integer> turnOrderSeatNos,
                              int roundNo,
                              State previousState,
                              TabletopGameVariant variant) {
        State state = new State();
        state.game = "DALMUTI";
        state.variantCode = variant.getCode();
        state.variantName = variant.getDisplayName();
        state.strippedDeckRule = strippedDeckVariant(variant);
        state.firstDealRevolutionRule = firstDealRevolutionVariant(variant);
        state.removedRanks = removedRanksFor(playerCount, state.strippedDeckRule);
        state.playerCount = playerCount;
        state.roundNo = Math.max(1, roundNo);
        state.turnOrderSeatNos = new ArrayList<>(turnOrderSeatNos);
        Map<Integer, Integer> previousScores = previousState == null
                ? Map.of()
                : previousState.players.stream().collect(Collectors.toMap(player -> player.seatNo, player -> player.score));
        List<Card> deck = newDeck(state.removedRanks);
        Collections.shuffle(deck);
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            PlayerState player = new PlayerState();
            player.seatNo = seatNo;
            player.role = roleForSeat(state.turnOrderSeatNos.indexOf(seatNo) + 1, playerCount);
            player.score = previousScores.getOrDefault(seatNo, 0);
            state.players.add(player);
        }
        int dealIndex = 0;
        for (Card card : deck) {
            int targetSeatNo = state.turnOrderSeatNos.get(dealIndex % playerCount);
            player(state, targetSeatNo).hand.add(card);
            dealIndex++;
        }
        return state;
    }

    private void beginRound(State state) {
        state.players.forEach(this::sortHand);
        state.activeSeatNo = greaterDalmuti(state).seatNo;
        state.leadSeatNo = state.activeSeatNo;
        state.phase = "PLAYING";
        detectRevolution(state);
        if ("PLAYING".equals(state.phase)) {
            beginTaxOrPlay(state);
        }
    }

    public State applyAction(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        if (state == null || "FINISHED".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String actionType = request == null || request.getActionType() == null
                ? ""
                : request.getActionType().trim().toUpperCase();
        switch (actionType) {
            case "DECLARE_REVOLUTION":
                declareRevolution(state, seatNo);
                playBots(state);
                return state;
            case "SKIP_REVOLUTION":
                skipRevolution(state, seatNo);
                playBots(state);
                return state;
            case "RETURN_TAX":
                returnTax(state, seatNo, request == null ? null : request.getCardIds());
                playBots(state);
                return state;
            case "PLAY":
                playCards(state, seatNo, request == null ? null : request.getCardIds());
                playBots(state);
                return state;
            case "PASS":
                pass(state, seatNo);
                playBots(state);
                return state;
            default:
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    public void playBots(State state) {
        if (state == null || state.botSeatNos == null || state.botSeatNos.isEmpty()) {
            return;
        }
        int guard = 0;
        while (!"FINISHED".equals(state.phase) && guard++ < 500) {
            if ("REVOLUTION_DECISION".equals(state.phase)) {
                Integer seatNo = state.revolutionEligibleSeatNos.stream()
                        .filter(seat -> isBot(state, seat))
                        .filter(seat -> !state.revolutionDeclinedSeatNos.contains(seat))
                        .findFirst()
                        .orElse(null);
                if (seatNo == null) {
                    return;
                }
                if (shouldBotDeclareRevolution(state, seatNo)) {
                    declareRevolution(state, seatNo);
                } else {
                    skipRevolution(state, seatNo);
                }
                continue;
            }
            if ("TAX_RETURN".equals(state.phase)) {
                TaxExchange exchange = state.taxExchanges.stream()
                        .filter(item -> !item.completed)
                        .filter(item -> isBot(state, item.dalmutiSeatNo))
                        .findFirst()
                        .orElse(null);
                if (exchange == null) {
                    return;
                }
                returnTax(state, exchange.dalmutiSeatNo, chooseBotTaxReturn(state, exchange));
                continue;
            }
            if (!"PLAYING".equals(state.phase) || !isBot(state, state.activeSeatNo)) {
                return;
            }
            BotPlay play = chooseBotPlay(state, state.activeSeatNo);
            if (play == null) {
                pass(state, state.activeSeatNo);
            } else {
                playCards(state, state.activeSeatNo, play.cardIds);
            }
        }
    }

    private void detectRevolution(State state) {
        if (state.firstDealRevolutionRule && state.roundNo == 1) {
            state.revolutionDeclared = true;
            addEvent(state, "AUTO_REVOLUTION", 0, null, 0, 0);
            PlayerState greaterPeon = greaterPeon(state);
            if (hasTwoJesters(greaterPeon)) {
                state.revolutionEligibleSeatNos = new ArrayList<>(List.of(greaterPeon.seatNo));
                state.phase = "REVOLUTION_DECISION";
            }
            return;
        }
        state.revolutionEligibleSeatNos = state.players.stream()
                .filter(this::hasTwoJesters)
                .map(player -> player.seatNo)
                .collect(Collectors.toList());
        if (!state.revolutionEligibleSeatNos.isEmpty()) {
            state.phase = "REVOLUTION_DECISION";
        }
    }

    private void declareRevolution(State state, int seatNo) {
        verifyPhase(state, "REVOLUTION_DECISION");
        if (!state.revolutionEligibleSeatNos.contains(seatNo)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        state.revolutionDeclared = true;
        state.revolutionSeatNo = seatNo;
        if (greaterPeon(state).seatNo == seatNo) {
            state.greaterRevolution = true;
            reverseRoles(state);
        }
        state.taxExchanges.clear();
        state.phase = "PLAYING";
        state.activeSeatNo = greaterDalmuti(state).seatNo;
        state.leadSeatNo = state.activeSeatNo;
        addEvent(state, "REVOLUTION", seatNo, null, 0, 0);
    }

    private void skipRevolution(State state, int seatNo) {
        verifyPhase(state, "REVOLUTION_DECISION");
        if (!state.revolutionEligibleSeatNos.contains(seatNo)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        if (!state.revolutionDeclinedSeatNos.contains(seatNo)) {
            state.revolutionDeclinedSeatNos.add(seatNo);
        }
        if (new HashSet<>(state.revolutionDeclinedSeatNos).containsAll(state.revolutionEligibleSeatNos)) {
            beginTaxOrPlay(state);
        }
    }

    private void beginTaxOrPlay(State state) {
        if (state.revolutionDeclared) {
            state.taxExchanges.clear();
            state.phase = "PLAYING";
            state.activeSeatNo = greaterDalmuti(state).seatNo;
            state.leadSeatNo = state.activeSeatNo;
            return;
        }
        prepareTaxExchanges(state);
        if (state.taxExchanges.isEmpty()) {
            state.phase = "PLAYING";
            state.activeSeatNo = greaterDalmuti(state).seatNo;
            state.leadSeatNo = state.activeSeatNo;
        } else {
            state.phase = "TAX_RETURN";
        }
    }

    private void prepareTaxExchanges(State state) {
        state.taxExchanges.clear();
        addTaxExchange(state, greaterDalmuti(state).seatNo, greaterPeon(state).seatNo, 2);
        addTaxExchange(state, lesserDalmuti(state).seatNo, lesserPeon(state).seatNo, 1);
    }

    private void addTaxExchange(State state, int dalmutiSeatNo, int peonSeatNo, int count) {
        PlayerState peon = player(state, peonSeatNo);
        PlayerState dalmuti = player(state, dalmutiSeatNo);
        if (peon.seatNo == dalmuti.seatNo || peon.hand.size() < count || dalmuti.hand.size() < count) {
            return;
        }
        TaxExchange exchange = new TaxExchange();
        exchange.dalmutiSeatNo = dalmutiSeatNo;
        exchange.peonSeatNo = peonSeatNo;
        exchange.count = count;
        exchange.peonCardIds = peon.hand.stream()
                .sorted(cardComparator())
                .limit(count)
                .map(card -> card.id)
                .collect(Collectors.toList());
        state.taxExchanges.add(exchange);
    }

    private void returnTax(State state, int seatNo, List<String> cardIds) {
        verifyPhase(state, "TAX_RETURN");
        TaxExchange exchange = state.taxExchanges.stream()
                .filter(item -> item.dalmutiSeatNo == seatNo && !item.completed)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
        List<String> selected = normalizedCardIds(cardIds);
        if (selected.size() != exchange.count) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState dalmuti = player(state, seatNo);
        if (!ownsCards(dalmuti, selected)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        exchange.dalmutiReturnCardIds = selected;
        exchange.completed = true;
        addEvent(state, "RETURN_TAX", seatNo, selected, selected.size(), 0);
        if (state.taxExchanges.stream().allMatch(item -> item.completed)) {
            applyTaxExchanges(state);
            state.phase = "PLAYING";
            state.activeSeatNo = greaterDalmuti(state).seatNo;
            state.leadSeatNo = state.activeSeatNo;
        }
    }

    private void applyTaxExchanges(State state) {
        for (TaxExchange exchange : state.taxExchanges) {
            PlayerState dalmuti = player(state, exchange.dalmutiSeatNo);
            PlayerState peon = player(state, exchange.peonSeatNo);
            List<Card> peonCards = removeCards(peon, exchange.peonCardIds);
            List<Card> dalmutiCards = removeCards(dalmuti, exchange.dalmutiReturnCardIds);
            dalmuti.hand.addAll(peonCards);
            peon.hand.addAll(dalmutiCards);
            sortHand(dalmuti);
            sortHand(peon);
        }
        addEvent(state, "TAX_APPLIED", 0, null, 0, 0);
    }

    private void playCards(State state, int seatNo, List<String> cardIds) {
        verifyPhase(state, "PLAYING");
        if (seatNo != state.activeSeatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        PlayerState player = player(state, seatNo);
        if (player.outOrder != null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        List<String> selectedIds = normalizedCardIds(cardIds);
        if (selectedIds.isEmpty() || !ownsCards(player, selectedIds)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        List<Card> selectedCards = player.hand.stream()
                .filter(card -> selectedIds.contains(card.id))
                .collect(Collectors.toList());
        PlaySet playSet = validatePlaySet(selectedCards);
        if (state.currentTrick != null) {
            if (playSet.count != state.currentTrick.count || playSet.rank >= state.currentTrick.rank) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
        removeCards(player, selectedIds);
        PlayedSet playedSet = new PlayedSet();
        playedSet.seatNo = seatNo;
        playedSet.rank = playSet.rank;
        playedSet.rankName = RANK_NAMES.get(playSet.rank);
        playedSet.count = playSet.count;
        playedSet.cardIds = selectedIds;
        state.currentTrick = playedSet;
        state.playPile.add(playedSet);
        state.consecutivePassSeatNos.clear();
        state.leadSeatNo = seatNo;
        addEvent(state, "PLAY", seatNo, selectedIds, playSet.count, playSet.rank);
        if (player.hand.isEmpty()) {
            markOut(state, player);
        }
        if (finishIfOnlyOneLeft(state)) {
            return;
        }
        state.activeSeatNo = nextSeatWithCards(state, seatNo);
    }

    private void pass(State state, int seatNo) {
        verifyPhase(state, "PLAYING");
        if (seatNo != state.activeSeatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        if (state.currentTrick == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (!state.consecutivePassSeatNos.contains(seatNo)) {
            state.consecutivePassSeatNos.add(seatNo);
        }
        addEvent(state, "PASS", seatNo, null, 0, 0);
        if (state.consecutivePassSeatNos.size() >= requiredPassesToClearTrick(state)) {
            int previousLeadSeatNo = state.leadSeatNo;
            state.currentTrick = null;
            state.consecutivePassSeatNos.clear();
            state.activeSeatNo = hasCards(player(state, previousLeadSeatNo))
                    ? previousLeadSeatNo
                    : nextSeatWithCards(state, previousLeadSeatNo);
            state.leadSeatNo = state.activeSeatNo;
            addEvent(state, "TRICK_CLEARED", state.activeSeatNo, null, 0, 0);
            return;
        }
        state.activeSeatNo = nextSeatWithCards(state, seatNo);
    }

    private int requiredPassesToClearTrick(State state) {
        int holdingCards = playersStillHoldingCards(state);
        if (state.currentTrick == null) {
            return holdingCards;
        }
        PlayerState trickLeader = player(state, state.currentTrick.seatNo);
        return hasCards(trickLeader) ? holdingCards - 1 : holdingCards;
    }

    private PlaySet validatePlaySet(List<Card> cards) {
        List<Card> nonJesters = cards.stream().filter(card -> !card.jester).collect(Collectors.toList());
        int rank;
        if (nonJesters.isEmpty()) {
            rank = JESTER_RANK;
        } else {
            rank = nonJesters.get(0).rank;
            if (nonJesters.stream().anyMatch(card -> card.rank != rank)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
        PlaySet playSet = new PlaySet();
        playSet.rank = rank;
        playSet.count = cards.size();
        return playSet;
    }

    private void markOut(State state, PlayerState player) {
        if (player.outOrder == null) {
            player.outOrder = state.outSeatNos.size() + 1;
            int gainedScore = player.hand.isEmpty() ? playersStillHoldingCards(state) : 0;
            player.roundScore += gainedScore;
            player.score += gainedScore;
            state.outSeatNos.add(player.seatNo);
            addEvent(state, "OUT", player.seatNo, null, 0, player.outOrder);
        }
    }

    private boolean finishIfOnlyOneLeft(State state) {
        List<PlayerState> left = state.players.stream()
                .filter(this::hasCards)
                .collect(Collectors.toList());
        if (left.size() > 1) {
            return false;
        }
        if (left.size() == 1) {
            markOut(state, left.get(0));
        }
        state.phase = "FINISHED";
        state.activeSeatNo = 0;
        state.leadSeatNo = 0;
        assignNextRoles(state);
        return true;
    }

    private void assignNextRoles(State state) {
        List<Integer> order = new ArrayList<>(state.outSeatNos);
        state.nextTurnOrderSeatNos = new ArrayList<>(order);
        for (int index = 0; index < order.size(); index++) {
            PlayerState player = player(state, order.get(index));
            player.nextRole = roleForSeat(index + 1, state.playerCount);
        }
    }

    private boolean shouldBotDeclareRevolution(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("DALMUTI", seatNo);
        boolean greaterPeon = greaterPeon(state).seatNo == seatNo;
        double pressure = greaterPeon ? 0.72 : 0.48;
        pressure += profile.riskTolerance * 0.18;
        pressure += profile.disruption * 0.12;
        return profile.noise("dalmuti-revolution", state.roundNo, state.events.size()) < pressure;
    }

    private List<String> chooseBotTaxReturn(State state, TaxExchange exchange) {
        PlayerState dalmuti = player(state, exchange.dalmutiSeatNo);
        return dalmuti.hand.stream()
                .sorted(Comparator.comparingInt((Card card) -> card.rank).reversed().thenComparing(card -> card.id))
                .limit(exchange.count)
                .map(card -> card.id)
                .collect(Collectors.toList());
    }

    private BotPlay chooseBotPlay(State state, int seatNo) {
        PlayerState player = player(state, seatNo);
        TabletopBotProfile profile = TabletopBotProfile.forSeat("DALMUTI", seatNo);
        List<BotPlay> candidates = state.currentTrick == null
                ? leadingBotPlays(player)
                : beatingBotPlays(player, state.currentTrick.count, state.currentTrick.rank);
        if (candidates.isEmpty()) {
            return null;
        }
        BotPlay best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        boolean leading = state.currentTrick == null;
        for (BotPlay candidate : candidates) {
            double score = botPlayScore(candidate, state, player, leading, profile);
            score += profile.noise("dalmuti-play", state.events.size(), candidate.rank * 31 + candidate.count) * 0.5;
            if (score > bestScore) {
                best = candidate;
                bestScore = score;
            }
        }
        if (state.currentTrick != null && best != null && best.rank <= 3 && player.hand.size() > best.count) {
            double conserve = profile.patience * 0.45 - profile.opportunism * 0.18;
            if (currentLeaderHandSize(state) <= 2) {
                conserve -= profile.disruption * 0.28;
            }
            if (profile.noise("dalmuti-pass", state.events.size(), best.rank) < conserve) {
                return null;
            }
        }
        return best;
    }

    private List<BotPlay> leadingBotPlays(PlayerState player) {
        List<BotPlay> candidates = new ArrayList<>();
        int maxCount = Math.min(4, player.hand.size());
        for (int count = 1; count <= maxCount; count++) {
            candidates.addAll(candidatePlays(player, count, JESTER_RANK + 1));
        }
        return candidates;
    }

    private List<BotPlay> beatingBotPlays(PlayerState player, int count, int currentRank) {
        return candidatePlays(player, count, currentRank);
    }

    private List<BotPlay> candidatePlays(PlayerState player, int count, int maxExclusiveRank) {
        List<Card> jesters = player.hand.stream().filter(card -> card.jester).collect(Collectors.toList());
        Map<Integer, List<Card>> byRank = player.hand.stream()
                .filter(card -> !card.jester)
                .collect(Collectors.groupingBy(card -> card.rank, LinkedHashMap::new, Collectors.toList()));
        List<BotPlay> candidates = new ArrayList<>();
        for (Map.Entry<Integer, List<Card>> entry : byRank.entrySet()) {
            int rank = entry.getKey();
            if (rank >= maxExclusiveRank) {
                continue;
            }
            List<Card> rankCards = entry.getValue().stream()
                    .sorted(cardComparator())
                    .collect(Collectors.toList());
            int needJesters = Math.max(0, count - rankCards.size());
            if (needJesters > jesters.size() || rankCards.isEmpty()) {
                continue;
            }
            List<String> ids = new ArrayList<>();
            rankCards.stream().limit(Math.min(count, rankCards.size())).map(card -> card.id).forEach(ids::add);
            jesters.stream().limit(needJesters).map(card -> card.id).forEach(ids::add);
            if (ids.size() == count) {
                BotPlay play = new BotPlay();
                play.cardIds = ids;
                play.rank = rank;
                play.count = count;
                play.jesterCount = needJesters;
                play.naturalRankCount = rankCards.size();
                candidates.add(play);
            }
        }
        if (maxExclusiveRank > JESTER_RANK && jesters.size() >= count) {
            BotPlay play = new BotPlay();
            play.cardIds = jesters.stream().limit(count).map(card -> card.id).collect(Collectors.toList());
            play.rank = JESTER_RANK;
            play.count = count;
            play.jesterCount = count;
            play.naturalRankCount = 0;
            candidates.add(play);
        }
        return candidates;
    }

    private double botPlayScore(BotPlay play,
                                State state,
                                PlayerState player,
                                boolean leading,
                                TabletopBotProfile profile) {
        int handSize = player.hand.size();
        int remainingCards = handSize - play.count;
        if (remainingCards <= 0) {
            return 300.0 + play.count * 8.0 - play.jesterCount * 0.75;
        }

        double shedWeakCards = play.rank * (leading ? 1.0 : 0.55);
        double setPressure = play.count * (5.5 + profile.opportunism * 3.0);
        double conserveStrongCards = (JESTER_RANK - play.rank) * profile.patience * (leading ? 0.75 : 1.25);
        double finishPressure = remainingCards <= 3
                ? (4 - remainingCards) * (5.0 + profile.opportunism * 2.0) + play.count * 1.5
                : 0.0;
        double jesterPenalty = play.jesterCount * (leading
                ? 8.0 + profile.patience * 4.5
                : 5.0 + profile.patience * 4.0);
        if (remainingCards <= 2) {
            jesterPenalty *= 0.4;
        }
        if (play.jesterCount > 0 && play.naturalRankCount > 0 && remainingCards > 2) {
            jesterPenalty += play.jesterCount * (12.0 + profile.patience * 6.0);
        }
        double allJesterPenalty = play.rank == JESTER_RANK
                ? 14.0 + profile.patience * 6.0
                : 0.0;

        return shedWeakCards
                + setPressure
                + finishPressure
                + tablePressureScore(state, player.seatNo, play, leading, profile)
                + remainingShapeScore(player, play, profile)
                - conserveStrongCards
                - setBreakPenalty(play, remainingCards, profile)
                - jesterPenalty
                - allJesterPenalty;
    }

    private double setBreakPenalty(BotPlay play, int remainingCards, TabletopBotProfile profile) {
        if (remainingCards <= 0 || play.rank == JESTER_RANK || play.naturalRankCount <= play.count) {
            return 0.0;
        }
        int brokenCards = play.naturalRankCount - play.count;
        return (brokenCards + 1) * (4.5 + profile.patience * 5.0);
    }

    private double remainingShapeScore(PlayerState player, BotPlay play, TabletopBotProfile profile) {
        Set<String> playedIds = new HashSet<>(play.cardIds);
        Map<Integer, Integer> rankCounts = new LinkedHashMap<>();
        int remainingJesters = 0;
        for (Card card : player.hand) {
            if (playedIds.contains(card.id)) {
                continue;
            }
            if (card.jester) {
                remainingJesters++;
            } else {
                rankCounts.merge(card.rank, 1, Integer::sum);
            }
        }
        double score = remainingJesters * (2.0 + profile.patience * 2.0);
        for (Integer count : rankCounts.values()) {
            if (count >= 2) {
                score += count * (1.2 + profile.patience);
            } else {
                score -= 0.25;
            }
        }
        return score;
    }

    private double tablePressureScore(State state,
                                      int seatNo,
                                      BotPlay play,
                                      boolean leading,
                                      TabletopBotProfile profile) {
        int smallestOpponentHand = smallestOpponentHandSize(state, seatNo);
        double pressure = 0.0;
        if (smallestOpponentHand <= 3) {
            pressure += play.count * (1.5 + profile.disruption * 2.5);
        }
        if (leading && play.count >= 2) {
            pressure += play.count * (0.8 + profile.opportunism);
        }
        if (!leading && currentLeaderHandSize(state) <= 2) {
            pressure += 7.0 + profile.disruption * 5.0;
        }
        return pressure;
    }

    private int smallestOpponentHandSize(State state, int seatNo) {
        return state.players.stream()
                .filter(player -> player.seatNo != seatNo)
                .filter(this::hasCards)
                .mapToInt(player -> player.hand.size())
                .min()
                .orElse(Integer.MAX_VALUE);
    }

    private int currentLeaderHandSize(State state) {
        if (state.currentTrick == null) {
            return Integer.MAX_VALUE;
        }
        PlayerState leader = player(state, state.currentTrick.seatNo);
        return hasCards(leader) ? leader.hand.size() : 0;
    }

    private boolean isBot(State state, int seatNo) {
        return state.botSeatNos != null && state.botSeatNos.contains(seatNo);
    }

    private void reverseRoles(State state) {
        List<Integer> reversed = new ArrayList<>(turnOrderSeatNos(state));
        Collections.reverse(reversed);
        state.turnOrderSeatNos = reversed;
        assignCurrentRolesFromTurnOrder(state);
    }

    private int nextSeatWithCards(State state, int seatNo) {
        List<Integer> order = turnOrderSeatNos(state);
        int currentIndex = order.indexOf(seatNo);
        if (currentIndex < 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        for (int i = 1; i <= order.size(); i++) {
            int nextSeatNo = order.get((currentIndex + i) % order.size());
            if (hasCards(player(state, nextSeatNo))) {
                return nextSeatNo;
            }
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    private void validatePlayerCount(TabletopGameVariant variant, int playerCount) {
        if (variant.getGameCode() != TabletopGameCode.DALMUTI
                || playerCount < variant.getMinPlayers()
                || playerCount > variant.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private TabletopGameVariant normalizeVariant(TabletopGameVariant variant) {
        if (variant == null) {
            return TabletopGameVariant.DALMUTI_BASE;
        }
        return variant;
    }

    private boolean strippedDeckVariant(TabletopGameVariant variant) {
        return "STRIPPED_DECK".equals(variant.getCode());
    }

    private boolean firstDealRevolutionVariant(TabletopGameVariant variant) {
        return "FIRST_DEAL_REVOLUTION".equals(variant.getCode());
    }

    private boolean hasTwoJesters(PlayerState player) {
        return player.hand.stream().filter(card -> card.jester).count() == 2;
    }

    private List<Integer> removedRanksFor(int playerCount, boolean strippedDeckRule) {
        if (!strippedDeckRule) {
            return new ArrayList<>();
        }
        if (playerCount == 5) {
            return new ArrayList<>(List.of(12));
        }
        if (playerCount == 4) {
            return new ArrayList<>(List.of(11, 12));
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    private List<Integer> turnOrderSeatNos(State state) {
        if (state.turnOrderSeatNos == null
                || state.turnOrderSeatNos.size() != state.playerCount
                || !hasAllSeatNos(state.turnOrderSeatNos, state.playerCount)) {
            state.turnOrderSeatNos = initialTurnOrder(state.playerCount);
        }
        return state.turnOrderSeatNos;
    }

    private List<Integer> initialTurnOrder(int playerCount) {
        List<Integer> order = new ArrayList<>();
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            order.add(seatNo);
        }
        return order;
    }

    private boolean hasAllSeatNos(List<Integer> seatNos, int playerCount) {
        if (seatNos == null || seatNos.size() != playerCount) {
            return false;
        }
        Set<Integer> uniqueSeatNos = new HashSet<>(seatNos);
        if (uniqueSeatNos.size() != playerCount) {
            return false;
        }
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            if (!uniqueSeatNos.contains(seatNo)) {
                return false;
            }
        }
        return true;
    }

    private void assignCurrentRolesFromTurnOrder(State state) {
        List<Integer> order = turnOrderSeatNos(state);
        for (int index = 0; index < order.size(); index++) {
            PlayerState player = player(state, order.get(index));
            player.role = roleForSeat(index + 1, state.playerCount);
        }
    }

    private int playersStillHoldingCards(State state) {
        return (int) state.players.stream().filter(this::hasCards).count();
    }

    private boolean hasCards(PlayerState player) {
        return player.outOrder == null && !player.hand.isEmpty();
    }

    private List<Card> removeCards(PlayerState player, List<String> cardIds) {
        Set<String> idSet = new HashSet<>(cardIds);
        List<Card> removed = player.hand.stream()
                .filter(card -> idSet.contains(card.id))
                .collect(Collectors.toList());
        if (removed.size() != idSet.size()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.hand.removeIf(card -> idSet.contains(card.id));
        return removed;
    }

    private boolean ownsCards(PlayerState player, List<String> cardIds) {
        Set<String> handIds = player.hand.stream().map(card -> card.id).collect(Collectors.toSet());
        return new HashSet<>(cardIds).size() == cardIds.size() && handIds.containsAll(cardIds);
    }

    private List<String> normalizedCardIds(List<String> cardIds) {
        if (cardIds == null) {
            return List.of();
        }
        return cardIds.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isBlank())
                .collect(Collectors.toList());
    }

    private void verifyPhase(State state, String phase) {
        if (!phase.equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private PlayerState player(State state, int seatNo) {
        return state.players.stream()
                .filter(player -> player.seatNo == seatNo)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private PlayerState greaterDalmuti(State state) {
        return state.players.stream()
                .filter(player -> "GREATER_DALMUTI".equals(player.role))
                .findFirst()
                .orElseGet(() -> player(state, 1));
    }

    private PlayerState lesserDalmuti(State state) {
        return state.players.stream()
                .filter(player -> "LESSER_DALMUTI".equals(player.role))
                .findFirst()
                .orElseGet(() -> player(state, Math.min(2, state.playerCount)));
    }

    private PlayerState greaterPeon(State state) {
        return state.players.stream()
                .filter(player -> "GREATER_PEON".equals(player.role))
                .findFirst()
                .orElseGet(() -> player(state, state.playerCount));
    }

    private PlayerState lesserPeon(State state) {
        return state.players.stream()
                .filter(player -> "LESSER_PEON".equals(player.role))
                .findFirst()
                .orElseGet(() -> player(state, Math.max(1, state.playerCount - 1)));
    }

    private String roleForSeat(int rankSeatNo, int playerCount) {
        if (rankSeatNo == 1) {
            return "GREATER_DALMUTI";
        }
        if (rankSeatNo == 2) {
            return "LESSER_DALMUTI";
        }
        if (rankSeatNo == playerCount) {
            return "GREATER_PEON";
        }
        if (rankSeatNo == playerCount - 1) {
            return "LESSER_PEON";
        }
        return "MERCHANT";
    }

    private void sortHand(PlayerState player) {
        player.hand.sort(cardComparator());
    }

    private Comparator<Card> cardComparator() {
        return Comparator.comparingInt((Card card) -> card.rank)
                .thenComparing(card -> card.id);
    }

    private void addEvent(State state, String eventType, int seatNo, List<String> cardIds, int count, int rank) {
        Event event = new Event();
        event.eventNo = state.events.size() + 1;
        event.eventType = eventType;
        event.seatNo = seatNo;
        event.cardIds = cardIds == null ? List.of() : new ArrayList<>(cardIds);
        event.count = count;
        event.rank = rank;
        state.events.add(event);
    }

    private List<Integer> sanitizedBotSeatNos(int playerCount, List<Integer> botSeatNos) {
        if (botSeatNos == null || botSeatNos.isEmpty()) {
            return new ArrayList<>();
        }
        return botSeatNos.stream()
                .filter(seatNo -> seatNo != null && seatNo >= 1 && seatNo <= playerCount)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }

    private List<Card> newDeck(List<Integer> removedRanks) {
        Set<Integer> removedRankSet = removedRanks == null ? Set.of() : new HashSet<>(removedRanks);
        List<Card> deck = new ArrayList<>();
        for (int rank = 1; rank <= 12; rank++) {
            if (removedRankSet.contains(rank)) {
                continue;
            }
            for (int copy = 1; copy <= rank; copy++) {
                deck.add(card("R" + rank + "-" + copy, rank, RANK_NAMES.get(rank), false));
            }
        }
        deck.add(card("J-1", JESTER_RANK, RANK_NAMES.get(JESTER_RANK), true));
        deck.add(card("J-2", JESTER_RANK, RANK_NAMES.get(JESTER_RANK), true));
        return deck;
    }

    private Card card(String id, int rank, String name, boolean jester) {
        Card card = new Card();
        card.id = id;
        card.rank = rank;
        card.name = name;
        card.jester = jester;
        return card;
    }

    private static Map<Integer, String> rankNames() {
        Map<Integer, String> names = new LinkedHashMap<>();
        names.put(1, "위대한 달무티");
        names.put(2, "대주교");
        names.put(3, "시종장");
        names.put(4, "남작부인");
        names.put(5, "수도원장");
        names.put(6, "기사");
        names.put(7, "재봉사");
        names.put(8, "석공");
        names.put(9, "요리사");
        names.put(10, "양치기");
        names.put(11, "석공노동자");
        names.put(12, "농노");
        names.put(13, "광대");
        return names;
    }

    public static class State {
        public String game;
        public String variantCode;
        public String variantName;
        public boolean strippedDeckRule;
        public boolean firstDealRevolutionRule;
        public List<Integer> removedRanks = new ArrayList<>();
        public int playerCount;
        public int roundNo = 1;
        public String phase;
        public int activeSeatNo;
        public int leadSeatNo;
        public PlayedSet currentTrick;
        public boolean revolutionDeclared;
        public boolean greaterRevolution;
        public int revolutionSeatNo;
        public List<Integer> revolutionEligibleSeatNos = new ArrayList<>();
        public List<Integer> revolutionDeclinedSeatNos = new ArrayList<>();
        public List<Integer> consecutivePassSeatNos = new ArrayList<>();
        public List<Integer> outSeatNos = new ArrayList<>();
        public List<Integer> turnOrderSeatNos = new ArrayList<>();
        public List<Integer> nextTurnOrderSeatNos = new ArrayList<>();
        public List<Integer> botSeatNos = new ArrayList<>();
        public List<TabletopBotProfile.Snapshot> botProfiles = new ArrayList<>();
        public List<PlayerState> players = new ArrayList<>();
        public List<TaxExchange> taxExchanges = new ArrayList<>();
        public List<PlayedSet> playPile = new ArrayList<>();
        public List<Event> events = new ArrayList<>();
    }

    public static class PlayerState {
        public int seatNo;
        public String role;
        public String nextRole;
        public Integer outOrder;
        public int score;
        public int roundScore;
        public int handCount;
        public List<Card> hand = new ArrayList<>();
    }

    public static class Card {
        public String id;
        public int rank;
        public String name;
        public boolean jester;
    }

    public static class TaxExchange {
        public int dalmutiSeatNo;
        public int peonSeatNo;
        public int count;
        public List<String> peonCardIds = new ArrayList<>();
        public List<String> dalmutiReturnCardIds = new ArrayList<>();
        public boolean completed;
    }

    public static class PlayedSet {
        public int seatNo;
        public int rank;
        public String rankName;
        public int count;
        public List<String> cardIds = new ArrayList<>();
    }

    public static class Event {
        public int eventNo;
        public String eventType;
        public int seatNo;
        public List<String> cardIds = new ArrayList<>();
        public int count;
        public int rank;
    }

    private static class PlaySet {
        private int rank;
        private int count;
    }

    private static class BotPlay {
        private List<String> cardIds = new ArrayList<>();
        private int rank;
        private int count;
        private int jesterCount;
        private int naturalRankCount;
    }
}
