package community.game.tabletop.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.entity.TabletopGameVariant;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * 스플렌더(Splendor) 공식 90장 덱·10종 귀족·보석 토큰 엔진·AI 봇 규칙 구현.
 */
@Component
public class SplendorRules {
    public static final String GEM_DIAMOND = "DIAMOND";
    public static final String GEM_SAPPHIRE = "SAPPHIRE";
    public static final String GEM_EMERALD = "EMERALD";
    public static final String GEM_RUBY = "RUBY";
    public static final String GEM_ONYX = "ONYX";
    public static final String GEM_GOLD = "GOLD";

    public static final List<String> STANDARD_GEMS = List.of(
            GEM_DIAMOND, GEM_SAPPHIRE, GEM_EMERALD, GEM_RUBY, GEM_ONYX
    );
    public static final List<String> ALL_GEMS = List.of(
            GEM_DIAMOND, GEM_SAPPHIRE, GEM_EMERALD, GEM_RUBY, GEM_ONYX, GEM_GOLD
    );

    public static final int MAX_TOKENS = 10;
    public static final int MAX_RESERVED = 3;
    public static final int MARKET_SLOTS_PER_TIER = 4;
    private static final int MAX_EVENT_LOG = 36;
    private static final int MAX_BOT_STEPS = 48;

    public State newGame(TabletopGameVariant variant, int playerCount, List<Integer> botSeatNos) {
        return newGame(variant, playerCount, botSeatNos, new Random());
    }

    State newGame(TabletopGameVariant variant, int playerCount, List<Integer> botSeatNos, Random random) {
        if (playerCount < 2 || playerCount > 4) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        TabletopGameVariant resolved = variant == null ? TabletopGameVariant.SPLENDOR_BASE : variant;
        Random rng = random == null ? new Random() : random;

        State state = new State();
        state.game = "SPLENDOR";
        state.variantCode = resolved.getCode();
        state.variantName = resolved.getDisplayName();
        state.playerCount = playerCount;
        state.targetPoints = resolveTargetPoints(resolved);
        state.botSeatNos = botSeatNos == null ? new ArrayList<>() : new ArrayList<>(botSeatNos);
        state.botProfiles = TabletopBotProfile.snapshotsFor("SPLENDOR", state.botSeatNos);
        state.phase = "ACTION";
        state.activeSeatNo = 1;
        state.turnNo = 1;
        state.roundNo = 1;
        state.eventSeq = 0;

        int gemSupply = gemSupplyForPlayers(playerCount);
        state.bank = new LinkedHashMap<>();
        for (String gem : STANDARD_GEMS) {
            state.bank.put(gem, gemSupply);
        }
        state.bank.put(GEM_GOLD, 5);

        List<Card> tier1Deck = buildTier1Deck();
        List<Card> tier2Deck = buildTier2Deck();
        List<Card> tier3Deck = buildTier3Deck();
        Collections.shuffle(tier1Deck, rng);
        Collections.shuffle(tier2Deck, rng);
        Collections.shuffle(tier3Deck, rng);

        state.decks = new LinkedHashMap<>();
        state.market = new LinkedHashMap<>();
        state.deckCounts = new LinkedHashMap<>();
        dealTier(state, 1, tier1Deck);
        dealTier(state, 2, tier2Deck);
        dealTier(state, 3, tier3Deck);

        List<Noble> allNobles = buildNobles();
        Collections.shuffle(allNobles, rng);
        state.nobles = new ArrayList<>(allNobles.subList(0, Math.min(playerCount + 1, allNobles.size())));

        state.players = new ArrayList<>();
        for (int seat = 1; seat <= playerCount; seat++) {
            PlayerState player = new PlayerState();
            player.seatNo = seat;
            player.bot = state.botSeatNos.contains(seat);
            player.tokens = zeroGemMap(true);
            player.bonuses = zeroGemMap(false);
            player.purchasedCards = new ArrayList<>();
            player.reservedCards = new ArrayList<>();
            player.nobles = new ArrayList<>();
            state.players.add(player);
        }

        recordEvent(state, "GAME_STARTED", 0, null, null, null, null, null,
                String.format("스플렌더(%s · 목표 %d점)가 시작되었습니다.", resolved.getDisplayName(), state.targetPoints));

        playBots(state);
        return state;
    }

    public void applyAction(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        if (state == null || request == null || request.getActionType() == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if ("FINISHED".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (state.activeSeatNo != seatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }

        String action = request.getActionType().trim().toUpperCase(Locale.ROOT);
        applySingleSeatAction(state, seatNo, action, request);
        playBots(state);
    }

    private void applySingleSeatAction(State state, int seatNo, String action, TabletopGameRoomDto.ActionRequest request) {
        PlayerState player = requirePlayer(state, seatNo);

        if ("RETURN_TOKENS".equals(state.phase)) {
            if (!"RETURN_TOKENS".equals(action)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            handleReturnTokens(state, player, request.getResources());
            return;
        }

        if ("CHOOSE_NOBLE".equals(state.phase)) {
            if (!"CHOOSE_NOBLE".equals(action)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            handleChooseNoble(state, player, request.getPieceCode());
            return;
        }

        if (!"ACTION".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        switch (action) {
            case "TAKE_GEMS":
                handleTakeGems(state, player, request.getResources());
                break;
            case "BUY_CARD":
                handleBuyCard(state, player, request.getPieceCode());
                break;
            case "RESERVE_CARD":
                handleReserveCard(state, player, request.getPieceCode(), request.getDiceCount());
                break;
            case "PASS":
                handlePass(state, player);
                break;
            default:
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void handleTakeGems(State state, PlayerState player, Map<String, Integer> requestedRaw) {
        Map<String, Integer> requested = normalizeGemCounts(requestedRaw, false);
        if (requested.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        int totalTaken = requested.values().stream().mapToInt(Integer::intValue).sum();
        if (requested.size() == 1) {
            Map.Entry<String, Integer> entry = requested.entrySet().iterator().next();
            String gem = entry.getKey();
            int count = entry.getValue();
            int available = state.bank.getOrDefault(gem, 0);
            if (count == 2) {
                if (available < 4) {
                    throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
                }
            } else if (count == 1) {
                if (available < 1) {
                    throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
                }
            } else {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        } else if (requested.size() <= 3) {
            for (Map.Entry<String, Integer> entry : requested.entrySet()) {
                if (entry.getValue() != 1) {
                    throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
                }
                if (state.bank.getOrDefault(entry.getKey(), 0) < 1) {
                    throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
                }
            }
        } else {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        if (totalTaken <= 0 || totalTaken > 3) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        for (Map.Entry<String, Integer> entry : requested.entrySet()) {
            String gem = entry.getKey();
            int qty = entry.getValue();
            state.bank.put(gem, state.bank.getOrDefault(gem, 0) - qty);
            player.tokens.put(gem, player.tokens.getOrDefault(gem, 0) + qty);
        }

        String desc = formatGemSummary(requested);
        recordEvent(state, "TAKE_GEMS", player.seatNo, null, null, null, requested, null,
                String.format("%d번 플레이어가 보석 %s을(를) 가져왔습니다.", player.seatNo, desc));

        afterMainAction(state, player);
    }

    private void handleReserveCard(State state, PlayerState player, String cardId, Integer blindTier) {
        if (player.reservedCards.size() >= MAX_RESERVED) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        Card reserved = null;
        int tier = 0;
        boolean blind = false;

        if (cardId != null && !cardId.isBlank()) {
            String normalizedId = cardId.trim();
            for (int t = 1; t <= 3; t++) {
                List<Card> row = state.market.get(String.valueOf(t));
                if (row == null) continue;
                for (int i = 0; i < row.size(); i++) {
                    Card candidate = row.get(i);
                    if (candidate != null && normalizedId.equals(candidate.id)) {
                        reserved = candidate;
                        tier = t;
                        row.remove(i);
                        refillMarketSlot(state, t, i);
                        break;
                    }
                }
                if (reserved != null) break;
            }
            if (reserved == null) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        } else if (blindTier != null && blindTier >= 1 && blindTier <= 3) {
            List<Card> deck = state.decks.get(String.valueOf(blindTier));
            if (deck == null || deck.isEmpty()) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            reserved = deck.remove(0);
            updateDeckCount(state, blindTier);
            tier = blindTier;
            blind = true;
        } else {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        ReservedCard entry = new ReservedCard();
        entry.card = reserved;
        entry.tier = tier;
        entry.blind = blind;
        entry.hidden = false;
        player.reservedCards.add(entry);

        Map<String, Integer> goldDelta = new LinkedHashMap<>();
        if (state.bank.getOrDefault(GEM_GOLD, 0) > 0) {
            state.bank.put(GEM_GOLD, state.bank.get(GEM_GOLD) - 1);
            player.tokens.put(GEM_GOLD, player.tokens.getOrDefault(GEM_GOLD, 0) + 1);
            goldDelta.put(GEM_GOLD, 1);
        }

        String msg = blind
                ? String.format("%d번 플레이어가 %d단계 덱에서 카드를 비공개 예약했습니다%s.",
                player.seatNo, tier, goldDelta.isEmpty() ? "" : " (황금 +1)")
                : String.format("%d번 플레이어가 %d단계 카드를 예약했습니다%s.",
                player.seatNo, tier, goldDelta.isEmpty() ? "" : " (황금 +1)");

        recordEvent(state, "RESERVE_CARD", player.seatNo, blind ? null : reserved.id, tier, null,
                goldDelta.isEmpty() ? null : goldDelta, null, msg);

        afterMainAction(state, player);
    }

    private void handleBuyCard(State state, PlayerState player, String cardId) {
        if (cardId == null || cardId.isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String normalizedId = cardId.trim();

        Card target = null;
        int marketTier = 0;
        int marketIdx = -1;
        int reservedIdx = -1;

        for (int t = 1; t <= 3; t++) {
            List<Card> row = state.market.get(String.valueOf(t));
            if (row == null) continue;
            for (int i = 0; i < row.size(); i++) {
                Card candidate = row.get(i);
                if (candidate != null && normalizedId.equals(candidate.id)) {
                    target = candidate;
                    marketTier = t;
                    marketIdx = i;
                    break;
                }
            }
            if (target != null) break;
        }

        if (target == null) {
            for (int i = 0; i < player.reservedCards.size(); i++) {
                ReservedCard rc = player.reservedCards.get(i);
                if (rc != null && rc.card != null && normalizedId.equals(rc.card.id)) {
                    target = rc.card;
                    reservedIdx = i;
                    break;
                }
            }
        }

        if (target == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        Map<String, Integer> payment = computePayment(player, target);
        if (payment == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        // 토큰 지불 및 은행 반납
        for (Map.Entry<String, Integer> entry : payment.entrySet()) {
            String gem = entry.getKey();
            int qty = entry.getValue();
            if (qty <= 0) continue;
            player.tokens.put(gem, player.tokens.getOrDefault(gem, 0) - qty);
            state.bank.put(gem, state.bank.getOrDefault(gem, 0) + qty);
        }

        // 카드 획득 및 보충
        if (marketTier > 0) {
            List<Card> row = state.market.get(String.valueOf(marketTier));
            row.remove(marketIdx);
            refillMarketSlot(state, marketTier, marketIdx);
        } else if (reservedIdx >= 0) {
            player.reservedCards.remove(reservedIdx);
        }

        player.purchasedCards.add(target);
        player.purchasedCount = player.purchasedCards.size();
        player.bonuses.put(target.bonus, player.bonuses.getOrDefault(target.bonus, 0) + 1);
        player.prestige += target.points;

        String msg = String.format("%d번 플레이어가 %s 보너스 카드(%d점)를 구매했습니다.",
                player.seatNo, gemLabel(target.bonus), target.points);
        recordEvent(state, "BUY_CARD", player.seatNo, target.id, target.tier, null, null, payment, msg);

        afterMainAction(state, player);
    }

    private void handlePass(State state, PlayerState player) {
        if (hasAnyLegalMainAction(state, player)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        recordEvent(state, "PASS", player.seatNo, null, null, null, null, null,
                String.format("%d번 플레이어가 수행 가능한 행동이 없어 턴을 넘겼습니다.", player.seatNo));
        resolveNoblesAndAdvance(state, player);
    }

    private void handleReturnTokens(State state, PlayerState player, Map<String, Integer> rawReturn) {
        Map<String, Integer> returning = normalizeGemCounts(rawReturn, true);
        int sum = returning.values().stream().mapToInt(Integer::intValue).sum();
        if (sum != state.pendingReturnCount) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        for (Map.Entry<String, Integer> entry : returning.entrySet()) {
            String gem = entry.getKey();
            int qty = entry.getValue();
            if (qty <= 0 || player.tokens.getOrDefault(gem, 0) < qty) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
        for (Map.Entry<String, Integer> entry : returning.entrySet()) {
            String gem = entry.getKey();
            int qty = entry.getValue();
            player.tokens.put(gem, player.tokens.get(gem) - qty);
            state.bank.put(gem, state.bank.getOrDefault(gem, 0) + qty);
        }
        state.pendingReturnCount = 0;

        recordEvent(state, "RETURN_TOKENS", player.seatNo, null, null, null, null, returning,
                String.format("%d번 플레이어가 초과 토큰 %s을(를) 반납했습니다.", player.seatNo, formatGemSummary(returning)));

        resolveNoblesAndAdvance(state, player);
    }

    private void handleChooseNoble(State state, PlayerState player, String nobleId) {
        if (nobleId == null || nobleId.isBlank() || !state.pendingNobleIds.contains(nobleId.trim())) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        claimNoble(state, player, nobleId.trim());
        state.pendingNobleIds = new ArrayList<>();
        finishTurnAndAdvance(state, player);
    }

    private void afterMainAction(State state, PlayerState player) {
        int total = totalTokens(player);
        if (total > MAX_TOKENS) {
            state.phase = "RETURN_TOKENS";
            state.pendingReturnCount = total - MAX_TOKENS;
            return;
        }
        resolveNoblesAndAdvance(state, player);
    }

    private void resolveNoblesAndAdvance(State state, PlayerState player) {
        List<Noble> eligible = state.nobles.stream()
                .filter(noble -> meetsNobleRequirement(player, noble))
                .collect(Collectors.toList());

        if (eligible.size() == 1) {
            claimNoble(state, player, eligible.get(0).id);
        } else if (eligible.size() > 1) {
            state.phase = "CHOOSE_NOBLE";
            state.pendingNobleIds = eligible.stream().map(n -> n.id).collect(Collectors.toList());
            return;
        }
        finishTurnAndAdvance(state, player);
    }

    private void claimNoble(State state, PlayerState player, String nobleId) {
        Noble claimed = null;
        for (int i = 0; i < state.nobles.size(); i++) {
            if (nobleId.equals(state.nobles.get(i).id)) {
                claimed = state.nobles.remove(i);
                break;
            }
        }
        if (claimed == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        player.nobles.add(claimed);
        player.prestige += claimed.points;

        recordEvent(state, "NOBLE_VISIT", player.seatNo, null, null, claimed.id, null, null,
                String.format("귀족 %s이(가) %d번 플레이어를 방문했습니다! (+%d점)", claimed.name, player.seatNo, claimed.points));
    }

    private void finishTurnAndAdvance(State state, PlayerState player) {
        if (!state.finalRoundTriggered && player.prestige >= state.targetPoints) {
            state.finalRoundTriggered = true;
            state.finalRoundTriggerSeatNo = player.seatNo;
            recordEvent(state, "FINAL_ROUND", player.seatNo, null, null, null, null, null,
                    String.format("%d번 플레이어가 %d점을 돌파했습니다! 마지막 라운드가 진행됩니다.", player.seatNo, state.targetPoints));
        }

        if (state.finalRoundTriggered && state.activeSeatNo == state.playerCount) {
            finalizeGame(state);
            return;
        }

        int nextSeat = (state.activeSeatNo % state.playerCount) + 1;
        if (nextSeat == 1) {
            state.roundNo += 1;
        }
        state.activeSeatNo = nextSeat;
        state.turnNo += 1;
        state.phase = "ACTION";
        state.pendingReturnCount = 0;
        state.pendingNobleIds = new ArrayList<>();
    }

    private void finalizeGame(State state) {
        state.phase = "FINISHED";
        state.pendingReturnCount = 0;
        state.pendingNobleIds = new ArrayList<>();

        int bestPoints = state.players.stream().mapToInt(p -> p.prestige).max().orElse(0);
        int fewestCards = state.players.stream()
                .filter(p -> p.prestige == bestPoints)
                .mapToInt(p -> p.purchasedCards.size())
                .min()
                .orElse(Integer.MAX_VALUE);

        state.winnerSeatNos = new ArrayList<>();
        for (PlayerState p : state.players) {
            boolean win = p.prestige == bestPoints && p.purchasedCards.size() == fewestCards;
            p.winner = win;
            if (win) {
                state.winnerSeatNos.add(p.seatNo);
            }
        }
        state.winnerSeatNo = state.winnerSeatNos.isEmpty() ? null : state.winnerSeatNos.get(0);

        String winnerText = state.winnerSeatNos.stream()
                .map(s -> s + "번")
                .collect(Collectors.joining(", "));
        recordEvent(state, "GAME_FINISHED", state.winnerSeatNo == null ? 0 : state.winnerSeatNo, null, null, null, null, null,
                String.format("게임 종료! %s 플레이어가 %d점으로 우승했습니다.", winnerText, bestPoints));
    }

    /**
     * 조회자 좌석 기준으로 비공개 덱과 타인의 비공개 예약 카드를 마스킹한다.
     */
    public State sanitize(State source, Integer viewerSeatNo) {
        if (source == null) {
            return null;
        }
        State target = new State();
        target.game = source.game;
        target.variantCode = source.variantCode;
        target.variantName = source.variantName;
        target.playerCount = source.playerCount;
        target.targetPoints = source.targetPoints;
        target.botSeatNos = new ArrayList<>(source.botSeatNos == null ? List.of() : source.botSeatNos);
        target.botProfiles = TabletopBotProfile.copySnapshots(source.botProfiles, "SPLENDOR", target.botSeatNos);
        target.phase = source.phase;
        target.activeSeatNo = source.activeSeatNo;
        target.turnNo = source.turnNo;
        target.roundNo = source.roundNo;
        target.finalRoundTriggered = source.finalRoundTriggered;
        target.finalRoundTriggerSeatNo = source.finalRoundTriggerSeatNo;
        target.pendingReturnCount = source.pendingReturnCount;
        target.pendingNobleIds = new ArrayList<>(source.pendingNobleIds == null ? List.of() : source.pendingNobleIds);
        target.winnerSeatNo = source.winnerSeatNo;
        target.winnerSeatNos = new ArrayList<>(source.winnerSeatNos == null ? List.of() : source.winnerSeatNos);
        target.bank = new LinkedHashMap<>(source.bank == null ? Map.of() : source.bank);
        target.deckCounts = new LinkedHashMap<>(source.deckCounts == null ? Map.of() : source.deckCounts);
        // 덱 카드 순서는 항상 비공개
        target.decks = new LinkedHashMap<>();
        target.market = new LinkedHashMap<>();
        if (source.market != null) {
            for (Map.Entry<String, List<Card>> entry : source.market.entrySet()) {
                List<Card> copiedRow = new ArrayList<>();
                if (entry.getValue() != null) {
                    for (Card c : entry.getValue()) {
                        copiedRow.add(copyCard(c));
                    }
                }
                target.market.put(entry.getKey(), copiedRow);
            }
        }
        target.nobles = source.nobles == null
                ? new ArrayList<>()
                : source.nobles.stream().map(this::copyNoble).collect(Collectors.toList());
        target.eventSeq = source.eventSeq;
        target.lastEvent = copyEvent(source.lastEvent);
        target.events = source.events == null
                ? new ArrayList<>()
                : source.events.stream().map(this::copyEvent).collect(Collectors.toList());

        target.players = new ArrayList<>();
        if (source.players != null) {
            for (PlayerState p : source.players) {
                PlayerState np = new PlayerState();
                np.seatNo = p.seatNo;
                np.bot = p.bot;
                np.prestige = p.prestige;
                np.winner = p.winner;
                np.purchasedCount = p.purchasedCards == null ? p.purchasedCount : p.purchasedCards.size();
                np.tokens = new LinkedHashMap<>(p.tokens == null ? Map.of() : p.tokens);
                np.bonuses = new LinkedHashMap<>(p.bonuses == null ? Map.of() : p.bonuses);
                np.purchasedCards = p.purchasedCards == null
                        ? new ArrayList<>()
                        : p.purchasedCards.stream().map(this::copyCard).collect(Collectors.toList());
                np.nobles = p.nobles == null
                        ? new ArrayList<>()
                        : p.nobles.stream().map(this::copyNoble).collect(Collectors.toList());
                np.reservedCards = new ArrayList<>();
                boolean isOwner = viewerSeatNo != null && viewerSeatNo == p.seatNo;
                boolean revealAll = "FINISHED".equals(source.phase);
                if (p.reservedCards != null) {
                    for (ReservedCard rc : p.reservedCards) {
                        ReservedCard nrc = new ReservedCard();
                        nrc.tier = rc.tier;
                        nrc.blind = rc.blind;
                        if (rc.blind && !isOwner && !revealAll) {
                            nrc.hidden = true;
                            nrc.card = null;
                        } else {
                            nrc.hidden = false;
                            nrc.card = copyCard(rc.card);
                        }
                        np.reservedCards.add(nrc);
                    }
                }
                target.players.add(np);
            }
        }
        return target;
    }

    // ==================== AI Bot Engine ====================

    private void playBots(State state) {
        int guard = 0;
        while (!"FINISHED".equals(state.phase)
                && state.botSeatNos != null
                && state.botSeatNos.contains(state.activeSeatNo)
                && guard < MAX_BOT_STEPS) {
            guard++;
            int seatNo = state.activeSeatNo;
            PlayerState bot = requirePlayer(state, seatNo);
            TabletopBotProfile profile = TabletopBotProfile.forSeat("SPLENDOR", seatNo);

            if ("RETURN_TOKENS".equals(state.phase)) {
                Map<String, Integer> ret = chooseBotReturnTokens(state, bot);
                handleReturnTokens(state, bot, ret);
                continue;
            }

            if ("CHOOSE_NOBLE".equals(state.phase)) {
                String nobleId = state.pendingNobleIds.get(0);
                handleChooseNoble(state, bot, nobleId);
                continue;
            }

            executeBotMainAction(state, bot, profile);
        }
    }

    private void executeBotMainAction(State state, PlayerState bot, TabletopBotProfile profile) {
        // 1. 구매 가능한 카드 중 최고 가치 선택
        Card bestBuy = null;
        double bestBuyScore = Double.NEGATIVE_INFINITY;
        List<Card> buyCandidates = new ArrayList<>();
        for (ReservedCard rc : bot.reservedCards) {
            if (rc != null && rc.card != null) {
                buyCandidates.add(rc.card);
            }
        }
        for (int t = 3; t >= 1; t--) {
            List<Card> row = state.market.get(String.valueOf(t));
            if (row != null) {
                buyCandidates.addAll(row);
            }
        }

        for (Card card : buyCandidates) {
            Map<String, Integer> payment = computePayment(bot, card);
            if (payment == null) continue;
            double score = evaluateCardValue(state, bot, card, profile, true);
            if (bot.prestige + card.points >= state.targetPoints) {
                score += 100.0 + card.points * 10.0;
            }
            boolean isReserved = bot.reservedCards.stream().anyMatch(rc -> rc.card != null && card.id.equals(rc.card.id));
            if (isReserved) score += 2.2;
            score -= payment.getOrDefault(GEM_GOLD, 0) * 0.65;
            if (score > bestBuyScore) {
                bestBuyScore = score;
                bestBuy = card;
            }
        }

        if (bestBuy != null) {
            handleBuyCard(state, bot, bestBuy.id);
            return;
        }

        // 2. 가장 근접한 목표 카드 선정
        Card targetCard = pickBotTargetCard(state, bot, profile);
        Map<String, Integer> deficit = targetCard == null ? Map.of() : computeGemDeficit(bot, targetCard);

        // 3. 경쟁 견제 또는 황금 필요 시 전략적 예약
        if (targetCard != null
                && bot.reservedCards.size() < MAX_RESERVED
                && state.bank.getOrDefault(GEM_GOLD, 0) > 0
                && totalTokens(bot) <= 9) {
            int totalDef = deficit.values().stream().mapToInt(Integer::intValue).sum();
            boolean worthReserving = (targetCard.points >= 2 && totalDef <= 2)
                    || (targetCard.points >= 3 && totalDef <= 3 && profile.disruption >= 0.45);
            if (worthReserving) {
                handleReserveCard(state, bot, targetCard.id, null);
                return;
            }
        }

        // 4. 보석 가져오기 (부족분 최우선, 은행 4개 이상이면 같은 색 2개 고려)
        List<String> availableGems = STANDARD_GEMS.stream()
                .filter(g -> state.bank.getOrDefault(g, 0) > 0)
                .collect(Collectors.toList());

        if (!availableGems.isEmpty()) {
            List<String> doubleCandidates = availableGems.stream()
                    .filter(g -> state.bank.getOrDefault(g, 0) >= 4 && deficit.getOrDefault(g, 0) >= 2)
                    .sorted(Comparator.comparingInt((String g) -> deficit.getOrDefault(g, 0)).reversed())
                    .collect(Collectors.toList());
            if (!doubleCandidates.isEmpty() && (deficit.size() == 1 || totalTokens(bot) <= 8)) {
                handleTakeGems(state, bot, Map.of(doubleCandidates.get(0), 2));
                return;
            }

            Map<String, Double> gemWeights = new LinkedHashMap<>();
            for (String g : availableGems) {
                double w = deficit.getOrDefault(g, 0) * 4.5 + nobleGemWeight(state, bot, g) * 1.4;
                w += profile.noise("GEM_" + g, state.turnNo, g.hashCode()) * 0.4;
                gemWeights.put(g, w);
            }
            List<String> picked = availableGems.stream()
                    .sorted(Comparator.comparingDouble((String g) -> gemWeights.getOrDefault(g, 0.0)).reversed())
                    .limit(Math.min(3, availableGems.size()))
                    .collect(Collectors.toList());

            Map<String, Integer> takeMap = new LinkedHashMap<>();
            for (String g : picked) {
                takeMap.put(g, 1);
            }
            handleTakeGems(state, bot, takeMap);
            return;
        }

        // 5. 은행에 일반 보석이 아예 없으면 예약 시도
        if (bot.reservedCards.size() < MAX_RESERVED) {
            for (int t = 1; t <= 3; t++) {
                List<Card> row = state.market.get(String.valueOf(t));
                if (row != null && !row.isEmpty()) {
                    handleReserveCard(state, bot, row.get(0).id, null);
                    return;
                }
            }
            for (int t = 1; t <= 3; t++) {
                if (state.deckCounts.getOrDefault(String.valueOf(t), 0) > 0) {
                    handleReserveCard(state, bot, null, t);
                    return;
                }
            }
        }

        handlePass(state, bot);
    }

    private Card pickBotTargetCard(State state, PlayerState bot, TabletopBotProfile profile) {
        Card best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        List<Card> all = new ArrayList<>();
        for (ReservedCard rc : bot.reservedCards) {
            if (rc != null && rc.card != null) all.add(rc.card);
        }
        for (int t = 1; t <= 3; t++) {
            List<Card> row = state.market.get(String.valueOf(t));
            if (row != null) all.addAll(row);
        }
        for (Card c : all) {
            Map<String, Integer> def = computeGemDeficit(bot, c);
            int missing = def.values().stream().mapToInt(Integer::intValue).sum();
            double value = evaluateCardValue(state, bot, c, profile, false);
            double score = value - missing * 1.9;
            if (score > bestScore) {
                bestScore = score;
                best = c;
            }
        }
        return best;
    }

    private double evaluateCardValue(State state, PlayerState bot, Card card, TabletopBotProfile profile, boolean buyingNow) {
        double score = card.points * (3.6 + profile.opportunism * 1.2);
        // 초반 엔진 보너스 가치
        double engineWeight = bot.purchasedCards.size() < 6 ? 2.8 : 1.5;
        score += engineWeight + nobleGemWeight(state, bot, card.bonus) * 2.2;
        if (buyingNow) {
            // 구매 시 귀족 즉시 달성 여부
            int bonusAfter = bot.bonuses.getOrDefault(card.bonus, 0) + 1;
            for (Noble n : state.nobles) {
                if (meetsNobleRequirementWithExtra(bot, n, card.bonus, bonusAfter)) {
                    score += 12.0;
                    break;
                }
            }
        }
        score += profile.noise("CARD_" + card.id, state.turnNo, card.tier) * 0.35;
        return score;
    }

    private double nobleGemWeight(State state, PlayerState bot, String gem) {
        double weight = 0.0;
        for (Noble noble : state.nobles) {
            int req = noble.requirement.getOrDefault(gem, 0);
            int cur = bot.bonuses.getOrDefault(gem, 0);
            if (req > cur) {
                weight += 1.0 / Math.max(1, req - cur);
            }
        }
        return weight;
    }

    private Map<String, Integer> chooseBotReturnTokens(State state, PlayerState bot) {
        int need = state.pendingReturnCount;
        Card target = pickBotTargetCard(state, bot, TabletopBotProfile.forSeat("SPLENDOR", bot.seatNo));
        Map<String, Integer> needed = target == null ? Map.of() : computeGemDeficit(bot, target);

        Map<String, Integer> temp = new LinkedHashMap<>(bot.tokens);
        Map<String, Integer> ret = new LinkedHashMap<>();

        while (need > 0) {
            String pick = null;
            int lowestPriority = Integer.MAX_VALUE;
            for (String gem : ALL_GEMS) {
                int have = temp.getOrDefault(gem, 0);
                if (have <= 0) continue;
                int priority = GEM_GOLD.equals(gem) ? 100 : needed.getOrDefault(gem, 0) * 10 - have;
                if (priority < lowestPriority) {
                    lowestPriority = priority;
                    pick = gem;
                }
            }
            if (pick == null) break;
            temp.put(pick, temp.get(pick) - 1);
            ret.put(pick, ret.getOrDefault(pick, 0) + 1);
            need--;
        }
        return ret;
    }

    // ==================== Payment & Helpers ====================

    public Map<String, Integer> computePayment(PlayerState player, Card card) {
        if (player == null || card == null) return null;
        Map<String, Integer> pay = new LinkedHashMap<>();
        int goldNeeded = 0;
        for (String gem : STANDARD_GEMS) {
            int rawCost = card.cost == null ? 0 : card.cost.getOrDefault(gem, 0);
            int bonus = player.bonuses == null ? 0 : player.bonuses.getOrDefault(gem, 0);
            int effective = Math.max(0, rawCost - bonus);
            if (effective == 0) continue;
            int have = player.tokens == null ? 0 : player.tokens.getOrDefault(gem, 0);
            int useGem = Math.min(have, effective);
            if (useGem > 0) {
                pay.put(gem, useGem);
            }
            goldNeeded += (effective - useGem);
        }
        int haveGold = player.tokens == null ? 0 : player.tokens.getOrDefault(GEM_GOLD, 0);
        if (goldNeeded > haveGold) {
            return null;
        }
        if (goldNeeded > 0) {
            pay.put(GEM_GOLD, goldNeeded);
        }
        return pay;
    }

    private Map<String, Integer> computeGemDeficit(PlayerState player, Card card) {
        Map<String, Integer> def = new LinkedHashMap<>();
        int goldLeft = player.tokens.getOrDefault(GEM_GOLD, 0);
        for (String gem : STANDARD_GEMS) {
            int raw = card.cost.getOrDefault(gem, 0);
            int eff = Math.max(0, raw - player.bonuses.getOrDefault(gem, 0));
            int shortBy = Math.max(0, eff - player.tokens.getOrDefault(gem, 0));
            if (shortBy > 0) {
                int cover = Math.min(goldLeft, shortBy);
                goldLeft -= cover;
                int remain = shortBy - cover;
                if (remain > 0) {
                    def.put(gem, remain);
                }
            }
        }
        return def;
    }

    private boolean hasAnyLegalMainAction(State state, PlayerState player) {
        for (String gem : STANDARD_GEMS) {
            if (state.bank.getOrDefault(gem, 0) > 0) return true;
        }
        if (player.reservedCards.size() < MAX_RESERVED) {
            for (int t = 1; t <= 3; t++) {
                List<Card> row = state.market.get(String.valueOf(t));
                if (row != null && !row.isEmpty()) return true;
                if (state.deckCounts.getOrDefault(String.valueOf(t), 0) > 0) return true;
            }
        }
        for (ReservedCard rc : player.reservedCards) {
            if (rc != null && rc.card != null && computePayment(player, rc.card) != null) return true;
        }
        for (int t = 1; t <= 3; t++) {
            List<Card> row = state.market.get(String.valueOf(t));
            if (row == null) continue;
            for (Card c : row) {
                if (computePayment(player, c) != null) return true;
            }
        }
        return false;
    }

    private boolean meetsNobleRequirement(PlayerState player, Noble noble) {
        for (Map.Entry<String, Integer> req : noble.requirement.entrySet()) {
            if (player.bonuses.getOrDefault(req.getKey(), 0) < req.getValue()) {
                return false;
            }
        }
        return true;
    }

    private boolean meetsNobleRequirementWithExtra(PlayerState player, Noble noble, String extraGem, int newBonus) {
        for (Map.Entry<String, Integer> req : noble.requirement.entrySet()) {
            int have = Objects.equals(req.getKey(), extraGem)
                    ? newBonus
                    : player.bonuses.getOrDefault(req.getKey(), 0);
            if (have < req.getValue()) {
                return false;
            }
        }
        return true;
    }

    private void dealTier(State state, int tier, List<Card> deck) {
        String key = String.valueOf(tier);
        List<Card> row = new ArrayList<>();
        for (int i = 0; i < MARKET_SLOTS_PER_TIER && !deck.isEmpty(); i++) {
            row.add(deck.remove(0));
        }
        state.market.put(key, row);
        state.decks.put(key, deck);
        state.deckCounts.put(key, deck.size());
    }

    private void refillMarketSlot(State state, int tier, int slotIdx) {
        String key = String.valueOf(tier);
        List<Card> deck = state.decks.get(key);
        List<Card> row = state.market.get(key);
        if (deck != null && !deck.isEmpty() && row != null) {
            Card drawn = deck.remove(0);
            int insertIdx = Math.min(Math.max(0, slotIdx), row.size());
            row.add(insertIdx, drawn);
        }
        updateDeckCount(state, tier);
    }

    private void updateDeckCount(State state, int tier) {
        String key = String.valueOf(tier);
        List<Card> deck = state.decks.get(key);
        state.deckCounts.put(key, deck == null ? 0 : deck.size());
    }

    private int totalTokens(PlayerState player) {
        return player.tokens.values().stream().mapToInt(Integer::intValue).sum();
    }

    private PlayerState requirePlayer(State state, int seatNo) {
        return state.players.stream()
                .filter(p -> p.seatNo == seatNo)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
    }

    private Map<String, Integer> normalizeGemCounts(Map<String, Integer> raw, boolean allowGold) {
        if (raw == null || raw.isEmpty()) {
            return Map.of();
        }
        Map<String, Integer> out = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : raw.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue() == 0) {
                continue;
            }
            if (entry.getValue() < 0) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            String gem = entry.getKey().trim().toUpperCase(Locale.ROOT);
            boolean valid = allowGold ? ALL_GEMS.contains(gem) : STANDARD_GEMS.contains(gem);
            if (!valid) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            out.put(gem, out.getOrDefault(gem, 0) + entry.getValue());
        }
        return out;
    }

    private int resolveTargetPoints(TabletopGameVariant variant) {
        if (variant == TabletopGameVariant.SPLENDOR_QUICK) return 12;
        if (variant == TabletopGameVariant.SPLENDOR_ROYAL) return 18;
        return 15;
    }

    private int gemSupplyForPlayers(int playerCount) {
        if (playerCount == 2) return 4;
        if (playerCount == 3) return 5;
        return 7;
    }

    private Map<String, Integer> zeroGemMap(boolean includeGold) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (String gem : (includeGold ? ALL_GEMS : STANDARD_GEMS)) {
            map.put(gem, 0);
        }
        return map;
    }

    private void recordEvent(State state,
                             String type,
                             int seatNo,
                             String cardId,
                             Integer tier,
                             String nobleId,
                             Map<String, Integer> tokensDelta,
                             Map<String, Integer> paymentUsed,
                             String message) {
        state.eventSeq += 1;
        Event event = new Event();
        event.seq = state.eventSeq;
        event.type = type;
        event.seatNo = seatNo;
        event.cardId = cardId;
        event.tier = tier;
        event.nobleId = nobleId;
        event.tokensDelta = tokensDelta == null ? new LinkedHashMap<>() : new LinkedHashMap<>(tokensDelta);
        event.paymentUsed = paymentUsed == null ? new LinkedHashMap<>() : new LinkedHashMap<>(paymentUsed);
        event.message = message;
        state.lastEvent = event;
        if (state.events == null) {
            state.events = new ArrayList<>();
        }
        state.events.add(event);
        while (state.events.size() > MAX_EVENT_LOG) {
            state.events.remove(0);
        }
    }

    private String formatGemSummary(Map<String, Integer> gems) {
        return gems.entrySet().stream()
                .map(e -> gemLabel(e.getKey()) + " " + e.getValue() + "개")
                .collect(Collectors.joining(", "));
    }

    private String gemLabel(String gem) {
        if (GEM_DIAMOND.equals(gem)) return "다이아몬드";
        if (GEM_SAPPHIRE.equals(gem)) return "사파이어";
        if (GEM_EMERALD.equals(gem)) return "에메랄드";
        if (GEM_RUBY.equals(gem)) return "루비";
        if (GEM_ONYX.equals(gem)) return "오닉스";
        if (GEM_GOLD.equals(gem)) return "황금";
        return gem;
    }

    private Card copyCard(Card src) {
        if (src == null) return null;
        Card c = new Card();
        c.id = src.id;
        c.tier = src.tier;
        c.bonus = src.bonus;
        c.points = src.points;
        c.artworkTheme = src.artworkTheme;
        c.cost = src.cost == null ? new LinkedHashMap<>() : new LinkedHashMap<>(src.cost);
        return c;
    }

    private Noble copyNoble(Noble src) {
        if (src == null) return null;
        Noble n = new Noble();
        n.id = src.id;
        n.name = src.name;
        n.title = src.title;
        n.points = src.points;
        n.requirement = src.requirement == null ? new LinkedHashMap<>() : new LinkedHashMap<>(src.requirement);
        return n;
    }

    private Event copyEvent(Event src) {
        if (src == null) return null;
        Event e = new Event();
        e.seq = src.seq;
        e.type = src.type;
        e.seatNo = src.seatNo;
        e.cardId = src.cardId;
        e.tier = src.tier;
        e.nobleId = src.nobleId;
        e.tokensDelta = src.tokensDelta == null ? new LinkedHashMap<>() : new LinkedHashMap<>(src.tokensDelta);
        e.paymentUsed = src.paymentUsed == null ? new LinkedHashMap<>() : new LinkedHashMap<>(src.paymentUsed);
        e.message = src.message;
        return e;
    }

    // ==================== Authentic 90-Card Deck + 10 Nobles ====================

    private static String gemAt(int idx) {
        return STANDARD_GEMS.get(Math.floorMod(idx, 5));
    }

    private static Card makeCard(String id, int tier, String bonus, int points, String artworkTheme, Object... costPairs) {
        Card c = new Card();
        c.id = id;
        c.tier = tier;
        c.bonus = bonus;
        c.points = points;
        c.artworkTheme = artworkTheme;
        c.cost = new LinkedHashMap<>();
        for (int i = 0; i < costPairs.length; i += 2) {
            c.cost.put((String) costPairs[i], (Integer) costPairs[i + 1]);
        }
        return c;
    }

    static List<Card> buildTier1Deck() {
        List<Card> deck = new ArrayList<>(40);
        String[] themes = {"mine", "quarry", "atelier", "caravan", "forge", "harbor", "vault", "guild"};
        int seq = 1;
        for (int c = 0; c < 5; c++) {
            String bonus = gemAt(c);
            String g1 = gemAt(c + 1);
            String g2 = gemAt(c + 2);
            String g3 = gemAt(c + 3);
            String g4 = gemAt(c + 4);
            deck.add(makeCard("T1-" + seq++, 1, bonus, 0, themes[0], g1, 3));
            deck.add(makeCard("T1-" + seq++, 1, bonus, 0, themes[1], g2, 2, g3, 1));
            deck.add(makeCard("T1-" + seq++, 1, bonus, 0, themes[2], g1, 2, g4, 2));
            deck.add(makeCard("T1-" + seq++, 1, bonus, 0, themes[3], g1, 1, g2, 1, g3, 1, g4, 1));
            deck.add(makeCard("T1-" + seq++, 1, bonus, 0, themes[4], g1, 2, g2, 1, g3, 1, g4, 1));
            deck.add(makeCard("T1-" + seq++, 1, bonus, 0, themes[5], g2, 2, g3, 2, g4, 1));
            deck.add(makeCard("T1-" + seq++, 1, bonus, 0, themes[6], bonus, 1, g2, 3, g3, 1));
            deck.add(makeCard("T1-" + seq++, 1, bonus, 1, themes[7], g3, 4));
        }
        return deck;
    }

    static List<Card> buildTier2Deck() {
        List<Card> deck = new ArrayList<>(30);
        String[] themes = {"galleon", "foundry", "bazaar", "citadel", "exchange", "palazzo"};
        int seq = 1;
        for (int c = 0; c < 5; c++) {
            String bonus = gemAt(c);
            String g1 = gemAt(c + 1);
            String g2 = gemAt(c + 2);
            String g3 = gemAt(c + 3);
            String g4 = gemAt(c + 4);
            deck.add(makeCard("T2-" + seq++, 2, bonus, 1, themes[0], g1, 3, g2, 2, g3, 2));
            deck.add(makeCard("T2-" + seq++, 2, bonus, 1, themes[1], bonus, 2, g3, 3, g4, 3));
            deck.add(makeCard("T2-" + seq++, 2, bonus, 2, themes[2], g2, 5));
            deck.add(makeCard("T2-" + seq++, 2, bonus, 2, themes[3], g3, 5, g4, 3));
            deck.add(makeCard("T2-" + seq++, 2, bonus, 2, themes[4], g1, 4, g2, 2, g4, 1));
            deck.add(makeCard("T2-" + seq++, 2, bonus, 3, themes[5], bonus, 6));
        }
        return deck;
    }

    static List<Card> buildTier3Deck() {
        List<Card> deck = new ArrayList<>(20);
        String[] themes = {"cathedral", "crown", "sovereign", "imperial"};
        int seq = 1;
        for (int c = 0; c < 5; c++) {
            String bonus = gemAt(c);
            String g1 = gemAt(c + 1);
            String g2 = gemAt(c + 2);
            String g3 = gemAt(c + 3);
            String g4 = gemAt(c + 4);
            deck.add(makeCard("T3-" + seq++, 3, bonus, 3, themes[0], g1, 5, g2, 3, g3, 3, g4, 3));
            deck.add(makeCard("T3-" + seq++, 3, bonus, 4, themes[1], g4, 7));
            deck.add(makeCard("T3-" + seq++, 3, bonus, 4, themes[2], bonus, 3, g4, 6, g3, 3));
            deck.add(makeCard("T3-" + seq++, 3, bonus, 5, themes[3], bonus, 3, g4, 7));
        }
        return deck;
    }

    static List<Noble> buildNobles() {
        return new ArrayList<>(Arrays.asList(
                makeNoble("N-01", "메디치 공작", "피렌체 후원자", GEM_DIAMOND, 4, GEM_SAPPHIRE, 4),
                makeNoble("N-02", "이사벨라 여왕", "카스티야 왕실", GEM_SAPPHIRE, 4, GEM_EMERALD, 4),
                makeNoble("N-03", "카를 5세", "신성 로마 황제", GEM_EMERALD, 4, GEM_RUBY, 4),
                makeNoble("N-04", "마리아 공주", "부르고뉴 가문", GEM_RUBY, 4, GEM_ONYX, 4),
                makeNoble("N-05", "베네치아 총독", "아드리아 상단", GEM_ONYX, 4, GEM_DIAMOND, 4),
                makeNoble("N-06", "안 공작부인", "브르타뉴 궁정", GEM_DIAMOND, 3, GEM_SAPPHIRE, 3, GEM_EMERALD, 3),
                makeNoble("N-07", "프랑수아 1세", "르네상스 군주", GEM_SAPPHIRE, 3, GEM_EMERALD, 3, GEM_RUBY, 3),
                makeNoble("N-08", "술레이만 대제", "동방 무역 황제", GEM_EMERALD, 3, GEM_RUBY, 3, GEM_ONYX, 3),
                makeNoble("N-09", "헨리 8세", "튜더 왕가", GEM_RUBY, 3, GEM_ONYX, 3, GEM_DIAMOND, 3),
                makeNoble("N-10", "니콜로 대공", "밀라노 예술원", GEM_ONYX, 3, GEM_DIAMOND, 3, GEM_SAPPHIRE, 3)
        ));
    }

    private static Noble makeNoble(String id, String name, String title, Object... reqPairs) {
        Noble n = new Noble();
        n.id = id;
        n.name = name;
        n.title = title;
        n.points = 3;
        n.requirement = new LinkedHashMap<>();
        for (int i = 0; i < reqPairs.length; i += 2) {
            n.requirement.put((String) reqPairs[i], (Integer) reqPairs[i + 1]);
        }
        return n;
    }

    // ==================== State DTOs ====================

    public static class State {
        public String game;
        public String variantCode;
        public String variantName;
        public int playerCount;
        public int targetPoints;
        public List<Integer> botSeatNos = new ArrayList<>();
        public List<TabletopBotProfile.Snapshot> botProfiles = new ArrayList<>();
        public String phase;
        public int activeSeatNo;
        public int turnNo;
        public int roundNo;
        public boolean finalRoundTriggered;
        public Integer finalRoundTriggerSeatNo;
        public int pendingReturnCount;
        public List<String> pendingNobleIds = new ArrayList<>();
        public Integer winnerSeatNo;
        public List<Integer> winnerSeatNos = new ArrayList<>();
        public Map<String, Integer> bank = new LinkedHashMap<>();
        public Map<String, List<Card>> market = new LinkedHashMap<>();
        public Map<String, Integer> deckCounts = new LinkedHashMap<>();
        public Map<String, List<Card>> decks = new LinkedHashMap<>();
        public List<Noble> nobles = new ArrayList<>();
        public List<PlayerState> players = new ArrayList<>();
        public int eventSeq;
        public Event lastEvent;
        public List<Event> events = new ArrayList<>();
    }

    public static class PlayerState {
        public int seatNo;
        public boolean bot;
        public int prestige;
        public int purchasedCount;
        public boolean winner;
        public Map<String, Integer> tokens = new LinkedHashMap<>();
        public Map<String, Integer> bonuses = new LinkedHashMap<>();
        public List<Card> purchasedCards = new ArrayList<>();
        public List<ReservedCard> reservedCards = new ArrayList<>();
        public List<Noble> nobles = new ArrayList<>();
    }

    public static class Card {
        public String id;
        public int tier;
        public String bonus;
        public int points;
        public String artworkTheme;
        public Map<String, Integer> cost = new LinkedHashMap<>();
    }

    public static class ReservedCard {
        public int tier;
        public boolean blind;
        public boolean hidden;
        public Card card;
    }

    public static class Noble {
        public String id;
        public String name;
        public String title;
        public int points;
        public Map<String, Integer> requirement = new LinkedHashMap<>();
    }

    public static class Event {
        public int seq;
        public String type;
        public int seatNo;
        public String cardId;
        public Integer tier;
        public String nobleId;
        public Map<String, Integer> tokensDelta = new LinkedHashMap<>();
        public Map<String, Integer> paymentUsed = new LinkedHashMap<>();
        public String message;
    }
}
