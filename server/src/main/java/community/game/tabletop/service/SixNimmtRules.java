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
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Component
public class SixNimmtRules {
    private static final int CARD_MIN = 1;
    private static final int CARD_MAX = 104;
    private static final int ROW_COUNT = 4;
    private static final int HAND_SIZE = 10;
    private static final int ROW_LIMIT = 5;
    private static final int FINISH_PENALTY = 66;

    public State newGame(TabletopGameVariant variant, int playerCount) {
        TabletopGameVariant effectiveVariant = variant == null ? TabletopGameVariant.SIX_NIMMT_BASE : variant;
        if (effectiveVariant.getGameCode() != TabletopGameCode.SIX_NIMMT
                || playerCount < effectiveVariant.getMinPlayers()
                || playerCount > effectiveVariant.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        State state = new State();
        state.game = "SIX_NIMMT";
        state.variantCode = effectiveVariant.getCode();
        state.variantName = effectiveVariant.getDisplayName();
        state.playerCount = playerCount;
        state.roundNo = 0;
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            PlayerState player = new PlayerState();
            player.seatNo = seatNo;
            state.players.add(player);
        }
        dealRound(state);
        return state;
    }

    public State newGame(TabletopGameVariant variant, int playerCount, List<Integer> botSeatNos) {
        State state = newGame(variant, playerCount);
        state.botSeatNos = sanitizedBotSeatNos(playerCount, botSeatNos);
        state.botProfiles = TabletopBotProfile.snapshotsFor("SIX_NIMMT", state.botSeatNos);
        playBots(state, null);
        return state;
    }

    public State applyAction(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        return applyAction(state, seatNo, request, null);
    }

    public State applyAction(State state, int seatNo, TabletopGameRoomDto.ActionRequest request, Consumer<State> resolutionStepSink) {
        if (state == null || "FINISHED".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String actionType = request == null || request.getActionType() == null
                ? ""
                : request.getActionType().trim().toUpperCase();
        if ("SELECT_CARD".equals(actionType)) {
            selectCard(state, seatNo, request, resolutionStepSink);
            playBots(state, resolutionStepSink);
            return state;
        }
        if ("CHOOSE_ROW".equals(actionType)) {
            chooseRow(state, seatNo, request == null ? null : request.getAnchorX(), resolutionStepSink);
            playBots(state, resolutionStepSink);
            return state;
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    public void playBots(State state, Consumer<State> resolutionStepSink) {
        if (state == null || state.botSeatNos == null || state.botSeatNos.isEmpty()) {
            return;
        }
        int guard = 0;
        while (!"FINISHED".equals(state.phase) && guard++ < 500) {
            if ("ROW_CHOICE".equals(state.phase)) {
                if (!isBot(state, state.activeSeatNo)) {
                    return;
                }
                chooseRow(state, state.activeSeatNo, chooseBotRowIndex(state, state.activeSeatNo), resolutionStepSink);
                continue;
            }
            if (!"SELECTING".equals(state.phase)) {
                return;
            }
            Optional<PlayerState> nextBot = state.players.stream()
                    .filter(player -> isBot(state, player.seatNo))
                    .filter(player -> player.selectedCard == null)
                    .findFirst();
            if (nextBot.isEmpty()) {
                return;
            }
            selectBotCard(state, nextBot.get(), resolutionStepSink);
        }
    }

    public State sanitize(State source, Integer viewerSeatNo) {
        State target = new State();
        target.game = source.game;
        target.variantCode = source.variantCode;
        target.variantName = source.variantName;
        target.playerCount = source.playerCount;
        target.roundNo = source.roundNo;
        target.turnNo = source.turnNo;
        target.phase = source.phase;
        target.activeSeatNo = source.activeSeatNo;
        target.pendingCard = copyCard(source.pendingCard);
        target.botSeatNos = new ArrayList<>(source.botSeatNos);
        target.botProfiles = TabletopBotProfile.copySnapshots(source.botProfiles, "SIX_NIMMT", target.botSeatNos);
        target.selectedSeatNos = new ArrayList<>(source.selectedSeatNos);
        target.rows = source.rows.stream().map(this::copyRow).collect(Collectors.toList());
        target.revealedCards = source.revealedCards.stream().map(this::copyRevealedCard).collect(Collectors.toList());
        target.lastResolutionSteps = source.lastResolutionSteps.stream().map(this::copyResolutionStep).collect(Collectors.toList());
        target.lastRoundSummary = copyRoundSummary(source.lastRoundSummary);
        target.events = source.events.stream().map(this::copyEvent).collect(Collectors.toList());
        for (PlayerState player : source.players) {
            PlayerState next = new PlayerState();
            next.seatNo = player.seatNo;
            next.totalPenalty = player.totalPenalty;
            next.roundPenalty = player.roundPenalty;
            next.takenCardCount = player.takenCards.size();
            next.handCount = player.hand.size();
            next.winner = player.winner;
            next.selected = player.selectedCard != null;
            if (viewerSeatNo != null && viewerSeatNo == player.seatNo) {
                next.hand = copyCards(player.hand);
                next.selectedCard = copyCard(player.selectedCard);
            }
            target.players.add(next);
        }
        return target;
    }

    private void selectCard(State state, int seatNo, TabletopGameRoomDto.ActionRequest request, Consumer<State> resolutionStepSink) {
        if (!"SELECTING".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        if (player.selectedCard != null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String cardId = sanitizeSingleCardId(request == null ? null : request.getCardIds());
        Card card = removeCard(player.hand, cardId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
        card.seatNo = seatNo;
        card.selectedRowIndex = null;
        player.selectedCard = card;
        if (!state.selectedSeatNos.contains(seatNo)) {
            state.selectedSeatNos.add(seatNo);
        }
        addEvent(state, "SELECT_CARD", seatNo, card, null, 0);
        if (state.selectedSeatNos.size() == state.playerCount) {
            revealSelectedCards(state);
            resolveRevealedCards(state, resolutionStepSink);
        }
    }

    private void selectBotCard(State state, PlayerState player, Consumer<State> resolutionStepSink) {
        if (!"SELECTING".equals(state.phase) || player.selectedCard != null || player.hand.isEmpty()) {
            return;
        }
        Card card = chooseBotCard(state, player);
        player.hand.remove(card);
        card.seatNo = player.seatNo;
        card.selectedRowIndex = null;
        player.selectedCard = card;
        if (!state.selectedSeatNos.contains(player.seatNo)) {
            state.selectedSeatNos.add(player.seatNo);
        }
        addEvent(state, "SELECT_CARD", player.seatNo, card, null, 0);
        if (state.selectedSeatNos.size() == state.playerCount) {
            revealSelectedCards(state);
            resolveRevealedCards(state, resolutionStepSink);
        }
    }

    private void chooseRow(State state, int seatNo, Integer rowIndex, Consumer<State> resolutionStepSink) {
        if (!"ROW_CHOICE".equals(state.phase) || seatNo != state.activeSeatNo || state.pendingCard == null) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        int index = sanitizeRowIndex(rowIndex);
        Card chosenCard = state.pendingCard;
        takeRowAndPlace(state, index, chosenCard, "FORCED_ROW_PICK", true);
        markRevealedResolved(state, chosenCard);
        state.pendingCard = null;
        state.activeSeatNo = 0;
        emitResolutionStep(state, resolutionStepSink);
        resolveRevealedCards(state, resolutionStepSink);
    }

    private void revealSelectedCards(State state) {
        state.revealQueue.clear();
        state.revealedCards.clear();
        state.lastResolutionSteps.clear();
        for (PlayerState player : state.players) {
            if (player.selectedCard == null) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            PlayedCard played = new PlayedCard();
            played.seatNo = player.seatNo;
            played.card = player.selectedCard;
            state.revealQueue.add(played);
        }
        state.revealQueue.sort(Comparator.comparingInt(card -> card.card.value));
        for (PlayedCard played : state.revealQueue) {
            RevealedCard rc = new RevealedCard();
            rc.seatNo = played.seatNo;
            rc.card = copyCard(played.card);
            rc.resolved = false;
            state.revealedCards.add(rc);
        }
        state.players.forEach(player -> player.selectedCard = null);
        state.selectedSeatNos.clear();
        addEvent(state, "REVEAL", 0, null, state.revealQueue.stream()
                .map(played -> played.card.value)
                .collect(Collectors.toList()), 0);
    }

    private void resolveRevealedCards(State state, Consumer<State> resolutionStepSink) {
        while (!state.revealQueue.isEmpty()) {
            PlayedCard played = state.revealQueue.remove(0);
            int rowIndex = bestRowIndex(state, played.card);
            if (rowIndex < 0) {
                state.phase = "ROW_CHOICE";
                state.activeSeatNo = played.seatNo;
                state.pendingCard = played.card;
                addEvent(state, "ROW_CHOICE_REQUIRED", played.seatNo, played.card, null, 0);
                return;
            }
            placeOrTake(state, rowIndex, played);
            markRevealedResolved(state, played.card);
            emitResolutionStep(state, resolutionStepSink);
        }
        endTurnOrRound(state);
    }

    private void emitResolutionStep(State state, Consumer<State> resolutionStepSink) {
        if (resolutionStepSink != null) {
            resolutionStepSink.accept(state);
        }
    }

    private void placeOrTake(State state, int rowIndex, PlayedCard played) {
        Row row = state.rows.get(rowIndex);
        if (row.cards.size() >= ROW_LIMIT) {
            takeRowAndPlace(state, rowIndex, played.card, "SIXTH_CARD_BUST", false);
            return;
        }
        row.cards.add(played.card);
        addEvent(state, "PLACE_CARD", played.seatNo, played.card, List.of(rowIndex), 0);
        recordResolutionStep(state, played.seatNo, played.card, rowIndex, "PLACE", 0, List.of(), row.cards.size());
    }

    private void takeRowAndPlace(State state, int rowIndex, Card card, String outcome, boolean forcedChoice) {
        Row row = state.rows.get(rowIndex);
        List<Card> swept = copyCards(row.cards);
        int penalty = rowPenalty(row.cards);
        PlayerState player = player(state, card.seatNo);
        player.takenCards.addAll(swept);
        player.roundPenalty += penalty;
        row.cards = new ArrayList<>(List.of(card));
        // 6번째 카드 버스트는 TAKE_ROW, 최저 카드 강제 회수는 ROW_TAKEN 단일 이벤트로 기록한다.
        addEvent(state, forcedChoice ? "ROW_TAKEN" : "TAKE_ROW", card.seatNo, card, List.of(rowIndex), penalty);
        recordResolutionStep(state, card.seatNo, card, rowIndex, outcome, penalty, swept, 1);
    }

    private void markRevealedResolved(State state, Card card) {
        if (card == null || state.revealedCards == null) {
            return;
        }
        for (RevealedCard rc : state.revealedCards) {
            if (rc.card != null && rc.card.value == card.value) {
                rc.resolved = true;
                break;
            }
        }
    }

    private void recordResolutionStep(State state,
                                      int seatNo,
                                      Card card,
                                      int rowIndex,
                                      String outcome,
                                      int bullsCollected,
                                      List<Card> replacedCards,
                                      int resultingRowSize) {
        ResolutionStep step = new ResolutionStep();
        step.stepIndex = state.lastResolutionSteps.size();
        step.roundNo = state.roundNo;
        step.turnNo = state.turnNo;
        step.seatNo = seatNo;
        step.card = copyCard(card);
        step.targetRowIndex = rowIndex;
        step.outcome = outcome;
        step.bullsCollected = bullsCollected;
        step.replacedCards = copyCards(replacedCards);
        step.resultingRowSize = resultingRowSize;
        state.lastResolutionSteps.add(step);
    }

    private void endTurnOrRound(State state) {
        if (state.players.stream().allMatch(player -> player.hand.isEmpty())) {
            finishRound(state);
            return;
        }
        state.turnNo += 1;
        state.phase = "SELECTING";
        state.activeSeatNo = 0;
        addEvent(state, "NEXT_TURN", 0, null, null, 0);
    }

    private void finishRound(State state) {
        RoundSummary summary = new RoundSummary();
        summary.roundNo = state.roundNo;
        for (PlayerState player : state.players) {
            summary.roundPenaltiesBySeat.put(player.seatNo, player.roundPenalty);
            player.totalPenalty += player.roundPenalty;
            summary.totalPenaltiesBySeat.put(player.seatNo, player.totalPenalty);
        }
        state.lastRoundSummary = summary;
        addEvent(state, "ROUND_FINISHED", 0, null, null, 0);
        if (state.players.stream().anyMatch(player -> player.totalPenalty >= FINISH_PENALTY)) {
            finishGame(state);
            return;
        }
        dealRound(state);
    }

    private void finishGame(State state) {
        state.phase = "FINISHED";
        state.activeSeatNo = 0;
        int best = state.players.stream().mapToInt(player -> player.totalPenalty).min().orElse(0);
        state.players.forEach(player -> player.winner = player.totalPenalty == best);
        addEvent(state, "GAME_FINISHED", 0, null, null, best);
    }

    private void dealRound(State state) {
        state.roundNo += 1;
        state.turnNo = 1;
        state.phase = "SELECTING";
        state.activeSeatNo = 0;
        state.pendingCard = null;
        state.selectedSeatNos.clear();
        state.revealQueue.clear();
        state.rows.clear();
        state.deck = deck();
        Collections.shuffle(state.deck);
        for (PlayerState player : state.players) {
            player.hand.clear();
            player.selectedCard = null;
            player.takenCards.clear();
            player.roundPenalty = 0;
            player.winner = false;
            for (int i = 0; i < HAND_SIZE; i++) {
                player.hand.add(draw(state, player.seatNo));
            }
            player.hand.sort(Comparator.comparingInt(card -> card.value));
        }
        for (int rowIndex = 0; rowIndex < ROW_COUNT; rowIndex++) {
            Row row = new Row();
            row.index = rowIndex;
            row.cards.add(draw(state, 0));
            state.rows.add(row);
        }
        state.rows.sort(Comparator.comparingInt(row -> row.cards.get(0).value));
        for (int i = 0; i < state.rows.size(); i++) {
            state.rows.get(i).index = i;
        }
        addEvent(state, "ROUND_STARTED", 0, null, null, state.roundNo);
    }

    private Card draw(State state, int seatNo) {
        Card card = state.deck.remove(0);
        card.seatNo = seatNo;
        return card;
    }

    private List<Card> deck() {
        List<Card> deck = new ArrayList<>();
        for (int value = CARD_MIN; value <= CARD_MAX; value++) {
            Card card = new Card();
            card.id = "C" + value;
            card.value = value;
            card.bulls = bulls(value);
            deck.add(card);
        }
        return deck;
    }

    private int bestRowIndex(State state, Card card) {
        int bestIndex = -1;
        int bestTail = Integer.MIN_VALUE;
        for (int i = 0; i < state.rows.size(); i++) {
            int tail = tailValue(state.rows.get(i));
            if (tail < card.value && tail > bestTail) {
                bestTail = tail;
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    private Card chooseBotCard(State state, PlayerState player) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("SIX_NIMMT", player.seatNo);
        Set<Integer> seenCards = collectSeenCardValues(state, player);
        int unseenTotal = Math.max(1, (CARD_MAX - CARD_MIN + 1) - seenCards.size());
        int opponents = Math.max(1, state.playerCount - 1);
        int myLivePenalty = player.totalPenalty + player.roundPenalty;
        int maxOpponentPenalty = state.players.stream()
                .filter(p -> p.seatNo != player.seatNo)
                .mapToInt(p -> p.totalPenalty + p.roundPenalty)
                .max()
                .orElse(0);
        int minOpponentPenalty = state.players.stream()
                .filter(p -> p.seatNo != player.seatNo)
                .mapToInt(p -> p.totalPenalty + p.roundPenalty)
                .min()
                .orElse(myLivePenalty);

        Card bestCard = player.hand.get(0);
        double bestScore = Double.MAX_VALUE;
        for (Card card : player.hand) {
            double score = projectedBotCardRisk(
                    state,
                    player,
                    card,
                    profile,
                    seenCards,
                    unseenTotal,
                    opponents,
                    myLivePenalty,
                    maxOpponentPenalty,
                    minOpponentPenalty
            );
            score += profile.noise("six-card", state.turnNo, card.value) * 0.25;
            if (score < bestScore) {
                bestScore = score;
                bestCard = card;
            }
        }
        return bestCard;
    }

    private Set<Integer> collectSeenCardValues(State state, PlayerState self) {
        Set<Integer> seen = new HashSet<>();
        for (Row row : state.rows) {
            for (Card card : row.cards) {
                seen.add(card.value);
            }
        }
        for (PlayerState p : state.players) {
            for (Card taken : p.takenCards) {
                seen.add(taken.value);
            }
        }
        if (state.revealedCards != null) {
            for (RevealedCard rc : state.revealedCards) {
                if (rc.card != null) {
                    seen.add(rc.card.value);
                }
            }
        }
        if (self != null) {
            for (Card handCard : self.hand) {
                seen.add(handCard.value);
            }
        }
        return seen;
    }

    private int countUnseenBetween(int lowExclusive, int highExclusive, Set<Integer> seenCards) {
        int count = 0;
        for (int v = lowExclusive + 1; v < highExclusive; v++) {
            if (!seenCards.contains(v)) {
                count++;
            }
        }
        return count;
    }

    private double binomialAtLeast(int trials, int neededSuccesses, double p) {
        if (neededSuccesses <= 0) return 1.0;
        if (neededSuccesses > trials || p <= 0.0) return 0.0;
        if (p >= 1.0) return 1.0;
        double sum = 0.0;
        for (int k = neededSuccesses; k <= trials; k++) {
            sum += combination(trials, k) * Math.pow(p, k) * Math.pow(1.0 - p, trials - k);
        }
        return Math.min(1.0, Math.max(0.0, sum));
    }

    private double combination(int n, int k) {
        if (k < 0 || k > n) return 0.0;
        int kk = Math.min(k, n - k);
        double res = 1.0;
        for (int i = 1; i <= kk; i++) {
            res = res * (n - kk + i) / i;
        }
        return res;
    }

    private double projectedBotCardRisk(State state,
                                        PlayerState player,
                                        Card card,
                                        TabletopBotProfile profile,
                                        Set<Integer> seenCards,
                                        int unseenTotal,
                                        int opponents,
                                        int myLivePenalty,
                                        int maxOpponentPenalty,
                                        int minOpponentPenalty) {
        boolean dangerSurvival = myLivePenalty >= FINISH_PENALTY - 12;
        boolean killerEndgame = maxOpponentPenalty >= FINISH_PENALTY - 8 && myLivePenalty < minOpponentPenalty;
        double penaltyScale = dangerSurvival ? 1.45 : 1.0;

        int rowIndex = bestRowIndex(state, card);
        if (rowIndex < 0) {
            int lowestPenalty = state.rows.stream()
                    .mapToInt(row -> rowPenalty(row.cards))
                    .min()
                    .orElse(0);
            // 최저 카드 회수(Bailout): 1~2 소머리 저비용 행이 있으면 의도적 리셋을 합리적으로 평가한다.
            double cheapBailoutDiscount = lowestPenalty <= 2 ? (3.0 - lowestPenalty) * 1.6 : 0.0;
            return lowestPenalty * (6.2 + profile.patience * 1.8) * penaltyScale
                    + card.value * (0.12 + profile.patience * 0.03)
                    + card.bulls * 1.1
                    - cheapBailoutDiscount
                    - profile.riskTolerance * 1.8;
        }

        Row row = state.rows.get(rowIndex);
        int rowSize = row.cards.size();
        int rowPenalty = rowPenalty(row.cards);
        int tail = tailValue(row);
        int unseenBetween = countUnseenBetween(tail, card.value, seenCards);
        double singleOppBetweenProb = Math.min(0.85, (double) unseenBetween / Math.max(1, unseenTotal));

        // 내가 6번째 이상 카드가 되어 행을 떠안게 될 확률 (정확한 인원수/미공개 카드 수 기반)
        int slotsBeforeBust = Math.max(0, ROW_LIMIT - rowSize);
        double bustProb = rowSize >= ROW_LIMIT
                ? 1.0
                : binomialAtLeast(opponents, slotsBeforeBust, singleOppBetweenProb);

        double expectedBustPenalty = bustProb * (rowPenalty + 1.5) * (9.5 + profile.patience * 2.0) * penaltyScale;

        // 4장 행에 5번째로 꽂을 때: unseenBetween == 0 이면 이번 턴은 100% 안전!
        // 다만 5장 폭탄에 내 고벌점 카드(55 등)를 얹거나 내가 다음에 갇힐 리스크는 소머리 수에 비례해 반영한다.
        double fifthCardSetupCost = 0.0;
        if (rowSize == ROW_LIMIT - 1) {
            if (unseenBetween == 0) {
                double weaponBonus = killerEndgame ? 3.2 : (1.2 + profile.disruption * 1.6);
                fifthCardSetupCost = Math.max(0.0, card.bulls * 1.15 - weaponBonus) + rowPenalty * 0.25;
            } else {
                fifthCardSetupCost = (3.5 + rowPenalty * 0.9) * Math.min(1.0, unseenBetween / 3.0)
                        * (1.0 + profile.patience * 0.3 - profile.riskTolerance * 0.25);
            }
        }

        // 2인전(opponents == 1)에서는 3장 행이 한 턴에 터질 수 없으므로 불필요한 공포를 제거한다.
        double crowdingRisk = rowSize * (1.25 + profile.patience * 0.45);
        if (opponents == 1 && rowSize <= 3) {
            crowdingRisk *= 0.65;
        }

        // riskTolerance가 높을수록 간격(unseenBetween) 공포를 *줄이는* 정상 부호
        double gapUncertainty = unseenBetween * (0.22 - profile.riskTolerance * 0.09 + profile.patience * 0.07)
                * (1.0 + opponents * 0.12);
        double tightFitBonus = unseenBetween == 0
                ? (3.6 + profile.patience * 0.8)
                : Math.max(0, 6 - unseenBetween) * (0.45 + profile.patience * 0.2);

        // 안전한 짧은 행(1~3장)에 높은 소머리 카드(55, 11배수 등)를 털어내는 보너스 (후반 손패일수록 강화)
        double endgameUnloadBoost = player.hand.size() <= 4 ? 1.4 : 1.0;
        double highBullUnloadBonus = bustProb < 0.08 && rowSize <= 3
                ? card.bulls * (0.42 + profile.disruption * 0.35) * endgameUnloadBoost
                : 0.0;

        return expectedBustPenalty
                + fifthCardSetupCost
                + crowdingRisk
                + gapUncertainty
                - tightFitBonus
                - highBullUnloadBonus;
    }

    private int chooseBotRowIndex(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("SIX_NIMMT", seatNo);
        int bestIndex = 0;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < state.rows.size(); i++) {
            Row row = state.rows.get(i);
            int penalty = rowPenalty(row.cards);
            // 1순위: 무조건 소머리 벌점 최소화 (기존 row.cards.size() * 0.8 역전 버그 완전 제거)
            // 동점/근소 차이일 때만 공개된 revealQueue를 시뮬레이션해 상대가 폭탄 행을 밟게 유도한다.
            double oppDamageBonus = simulateOpponentPenaltyAfterChoice(state, i);
            double score = penalty * 100.0
                    - oppDamageBonus * (4.0 + profile.disruption * 4.0)
                    - row.cards.size() * 0.15 // 동점 소머리라면 긴 행을 리셋해 보드 여유 확보
                    + profile.noise("six-row", state.turnNo, i) * 0.05;
            if (score < bestScore) {
                bestScore = score;
                bestIndex = i;
            }
        }
        return bestIndex;
    }

    private double simulateOpponentPenaltyAfterChoice(State state, int chosenRowIndex) {
        if (state.revealQueue == null || state.revealQueue.isEmpty() || state.pendingCard == null) {
            return 0.0;
        }
        List<Row> simRows = state.rows.stream().map(this::copyRow).collect(Collectors.toList());
        simRows.get(chosenRowIndex).cards = new ArrayList<>(List.of(copyCard(state.pendingCard)));
        double opponentBulls = 0.0;
        for (PlayedCard queued : state.revealQueue) {
            if (queued == null || queued.card == null) {
                continue;
            }
            int bestIdx = -1;
            int bestTail = Integer.MIN_VALUE;
            for (int r = 0; r < simRows.size(); r++) {
                List<Card> cards = simRows.get(r).cards;
                int tail = cards.get(cards.size() - 1).value;
                if (tail < queued.card.value && tail > bestTail) {
                    bestTail = tail;
                    bestIdx = r;
                }
            }
            if (bestIdx < 0) {
                int minPen = simRows.stream().mapToInt(r -> rowPenalty(r.cards)).min().orElse(0);
                opponentBulls += minPen;
                int minIdx = 0;
                for (int r = 0; r < simRows.size(); r++) {
                    if (rowPenalty(simRows.get(r).cards) == minPen) {
                        minIdx = r;
                        break;
                    }
                }
                simRows.get(minIdx).cards = new ArrayList<>(List.of(copyCard(queued.card)));
            } else {
                Row target = simRows.get(bestIdx);
                if (target.cards.size() >= ROW_LIMIT) {
                    opponentBulls += rowPenalty(target.cards);
                    target.cards = new ArrayList<>(List.of(copyCard(queued.card)));
                } else {
                    target.cards.add(copyCard(queued.card));
                }
            }
        }
        return opponentBulls;
    }

    private boolean isBot(State state, int seatNo) {
        return state.botSeatNos != null && state.botSeatNos.contains(seatNo);
    }

    private int tailValue(Row row) {
        return row.cards.get(row.cards.size() - 1).value;
    }

    private int rowPenalty(List<Card> cards) {
        return cards.stream().mapToInt(card -> card.bulls).sum();
    }

    public int bulls(int value) {
        if (value == 55) return 7;
        if (value % 11 == 0) return 5;
        if (value % 10 == 0) return 3;
        if (value % 5 == 0) return 2;
        return 1;
    }

    private String sanitizeSingleCardId(List<String> cardIds) {
        if (cardIds == null || cardIds.size() != 1 || cardIds.get(0) == null || cardIds.get(0).isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return cardIds.get(0).trim();
    }

    private int sanitizeRowIndex(Integer rowIndex) {
        int index = rowIndex == null ? -1 : rowIndex;
        if (index < 0 || index >= ROW_COUNT) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return index;
    }

    private Optional<Card> removeCard(List<Card> hand, String cardId) {
        for (int i = 0; i < hand.size(); i++) {
            if (Objects.equals(hand.get(i).id, cardId)) {
                return Optional.of(hand.remove(i));
            }
        }
        return Optional.empty();
    }

    private PlayerState player(State state, int seatNo) {
        return state.players.stream()
                .filter(player -> player.seatNo == seatNo)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private void addEvent(State state, String eventType, int seatNo, Card card, List<Integer> rowIndexes, int value) {
        Event event = new Event();
        event.eventNo = state.events.stream().mapToInt(item -> item.eventNo).max().orElse(0) + 1;
        event.eventType = eventType;
        event.seatNo = seatNo;
        event.cardValue = card == null ? null : card.value;
        event.cardBulls = card == null ? null : card.bulls;
        event.rowIndexes = rowIndexes == null ? new ArrayList<>() : new ArrayList<>(rowIndexes);
        event.value = value;
        state.events.add(event);
        if (state.events.size() > 80) {
            state.events = new ArrayList<>(state.events.subList(state.events.size() - 80, state.events.size()));
        }
    }

    private List<Card> copyCards(List<Card> source) {
        return source.stream().map(this::copyCard).collect(Collectors.toList());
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

    private Card copyCard(Card source) {
        if (source == null) return null;
        Card target = new Card();
        target.id = source.id;
        target.value = source.value;
        target.bulls = source.bulls;
        target.seatNo = source.seatNo;
        target.selectedRowIndex = source.selectedRowIndex;
        return target;
    }

    private Row copyRow(Row source) {
        Row target = new Row();
        target.index = source.index;
        target.cards = copyCards(source.cards);
        return target;
    }

    private RevealedCard copyRevealedCard(RevealedCard source) {
        RevealedCard target = new RevealedCard();
        target.seatNo = source.seatNo;
        target.card = copyCard(source.card);
        target.resolved = source.resolved;
        return target;
    }

    private ResolutionStep copyResolutionStep(ResolutionStep source) {
        ResolutionStep target = new ResolutionStep();
        target.stepIndex = source.stepIndex;
        target.roundNo = source.roundNo;
        target.turnNo = source.turnNo;
        target.seatNo = source.seatNo;
        target.card = copyCard(source.card);
        target.targetRowIndex = source.targetRowIndex;
        target.outcome = source.outcome;
        target.bullsCollected = source.bullsCollected;
        target.replacedCards = copyCards(source.replacedCards);
        target.resultingRowSize = source.resultingRowSize;
        return target;
    }

    private RoundSummary copyRoundSummary(RoundSummary source) {
        if (source == null) return null;
        RoundSummary target = new RoundSummary();
        target.roundNo = source.roundNo;
        target.roundPenaltiesBySeat = new LinkedHashMap<>(source.roundPenaltiesBySeat);
        target.totalPenaltiesBySeat = new LinkedHashMap<>(source.totalPenaltiesBySeat);
        return target;
    }

    private Event copyEvent(Event source) {
        Event target = new Event();
        target.eventNo = source.eventNo;
        target.eventType = source.eventType;
        target.seatNo = source.seatNo;
        boolean hiddenSelection = "SELECT_CARD".equals(source.eventType);
        target.cardValue = hiddenSelection ? null : source.cardValue;
        target.cardBulls = hiddenSelection ? null : source.cardBulls;
        target.rowIndexes = new ArrayList<>(source.rowIndexes);
        target.value = source.value;
        return target;
    }

    public static class State {
        public String game;
        public String variantCode;
        public String variantName;
        public int playerCount;
        public int roundNo;
        public int turnNo;
        public String phase;
        public int activeSeatNo;
        public Card pendingCard;
        public List<Integer> botSeatNos = new ArrayList<>();
        public List<TabletopBotProfile.Snapshot> botProfiles = new ArrayList<>();
        public List<Card> deck = new ArrayList<>();
        public List<Row> rows = new ArrayList<>();
        public List<PlayerState> players = new ArrayList<>();
        public List<Integer> selectedSeatNos = new ArrayList<>();
        public List<PlayedCard> revealQueue = new ArrayList<>();
        public List<RevealedCard> revealedCards = new ArrayList<>();
        public List<ResolutionStep> lastResolutionSteps = new ArrayList<>();
        public RoundSummary lastRoundSummary;
        public List<Event> events = new ArrayList<>();
    }

    public static class RevealedCard {
        public int seatNo;
        public Card card;
        public boolean resolved;
    }

    public static class ResolutionStep {
        public int stepIndex;
        public int roundNo;
        public int turnNo;
        public int seatNo;
        public Card card;
        public int targetRowIndex;
        public String outcome;
        public int bullsCollected;
        public List<Card> replacedCards = new ArrayList<>();
        public int resultingRowSize;
    }

    public static class RoundSummary {
        public int roundNo;
        public Map<Integer, Integer> roundPenaltiesBySeat = new LinkedHashMap<>();
        public Map<Integer, Integer> totalPenaltiesBySeat = new LinkedHashMap<>();
    }

    public static class PlayerState {
        public int seatNo;
        public int totalPenalty;
        public int roundPenalty;
        public int handCount;
        public int takenCardCount;
        public boolean selected;
        public boolean winner;
        public List<Card> hand = new ArrayList<>();
        public Card selectedCard;
        public List<Card> takenCards = new ArrayList<>();
    }

    public static class Row {
        public int index;
        public List<Card> cards = new ArrayList<>();
    }

    public static class Card {
        public String id;
        public int value;
        public int bulls;
        public int seatNo;
        public Integer selectedRowIndex;
    }

    public static class PlayedCard {
        public int seatNo;
        public Card card;
    }

    public static class Event {
        public int eventNo;
        public String eventType;
        public int seatNo;
        public Integer cardValue;
        public Integer cardBulls;
        public List<Integer> rowIndexes = new ArrayList<>();
        public int value;
    }
}
