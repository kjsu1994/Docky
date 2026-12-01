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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class PokerRules {
    private static final String[] SUITS = {"SPADES", "HEARTS", "DIAMONDS", "CLUBS"};
    private static final int MAX_EVENTS = 80;

    public State newGame(TabletopGameVariant variant, int humanCount) {
        TabletopGameVariant effectiveVariant = variant == null ? TabletopGameVariant.POKER_BASE : variant;
        int defaultBotCount = humanCount == 1 ? Math.min(4, effectiveVariant.getMaxPlayers()) - humanCount : 0;
        return newGame(effectiveVariant, humanCount, defaultBotCount);
    }

    public State newGame(TabletopGameVariant variant, int humanCount, int botCount) {
        TabletopGameVariant effectiveVariant = variant == null ? TabletopGameVariant.POKER_BASE : variant;
        int playerCount = humanCount + botCount;
        if (effectiveVariant.getGameCode() != TabletopGameCode.POKER
                || humanCount < effectiveVariant.getMinPlayers()
                || botCount < 0
                || playerCount < effectiveVariant.getMinPlayers()
                || playerCount > effectiveVariant.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        State state = new State();
        state.game = "POKER";
        state.variantCode = effectiveVariant.getCode();
        state.variantName = effectiveVariant.getDisplayName();
        state.mode = modeFor(effectiveVariant);
        state.humanCount = humanCount;
        applyPreset(state, effectiveVariant);
        state.playerCount = playerCount;

        List<Integer> botSeatNos = new ArrayList<>();
        for (int seatNo = 1; seatNo <= state.playerCount; seatNo++) {
            PlayerState player = new PlayerState();
            player.seatNo = seatNo;
            player.bot = seatNo > humanCount;
            TabletopBotProfile botProfile = player.bot ? TabletopBotProfile.forSeat("POKER", seatNo) : null;
            player.name = player.bot ? botProfile.name : "플레이어 " + seatNo;
            player.botStyle = player.bot ? pokerBotStyleLabel(botProfile) : "";
            player.chips = state.initialChips;
            if (player.bot) {
                botSeatNos.add(seatNo);
            }
            state.players.add(player);
        }
        state.botProfiles = TabletopBotProfile.snapshotsFor("POKER", botSeatNos);

        addEvent(state, "GAME_STARTED", 0, isFiveCardDraw(state) ? "5장 드로우 포커를 시작했습니다." : "리밋 텍사스 홀덤을 시작했습니다.");
        startNextHand(state);
        playBots(state);
        return state;
    }

    public State applyAction(State state, int seatNo, TabletopGameRoomDto.ActionRequest request) {
        if (state == null || "FINISHED".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String actionType = request == null || request.getActionType() == null
                ? ""
                : request.getActionType().trim().toUpperCase();
        if ("NEXT_HAND".equals(actionType)) {
            if (!"HAND_FINISHED".equals(state.phase)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            startNextHand(state);
            playBots(state);
            return state;
        }
        if (isFiveCardDraw(state) && "DRAW".equals(state.phase)) {
            if (!"DRAW_CARDS".equals(actionType) && !"DRAW".equals(actionType) && !"STAND_PAT".equals(actionType)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            PlayerState player = player(state, seatNo);
            if (player == null || player.bot || player.folded || state.activeSeatNo != seatNo) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            applyDrawAction(state, player, request == null ? List.of() : request.getCardIds(), false);
            playBots(state);
            return state;
        }
        if (!isBettingPhase(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        PlayerState player = player(state, seatNo);
        if (player == null || player.bot || player.folded || player.allIn || state.activeSeatNo != seatNo) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        applyBettingAction(state, player, normalizeAction(actionType), false);
        afterAction(state);
        playBots(state);
        return state;
    }

    public State sanitize(State source, Integer viewerSeatNo) {
        State target = new State();
        target.game = source.game;
        target.variantCode = source.variantCode;
        target.variantName = source.variantName;
        target.mode = source.mode;
        target.playerCount = source.playerCount;
        target.humanCount = source.humanCount;
        target.initialChips = source.initialChips;
        target.ante = source.ante;
        target.smallBlind = source.smallBlind;
        target.bigBlind = source.bigBlind;
        target.maxDrawCards = source.maxDrawCards;
        target.maxHands = source.maxHands;
        target.handNo = source.handNo;
        target.phase = source.phase;
        target.dealerSeatNo = source.dealerSeatNo;
        target.smallBlindSeatNo = source.smallBlindSeatNo;
        target.bigBlindSeatNo = source.bigBlindSeatNo;
        target.activeSeatNo = source.activeSeatNo;
        target.currentBet = source.currentBet;
        target.pot = source.pot;
        target.lastPot = source.lastPot;
        target.streetRaiseCount = source.streetRaiseCount;
        target.actionSeq = source.actionSeq;
        target.winnerSeatNo = source.winnerSeatNo;
        target.resultTitle = source.resultTitle;
        target.resultDetail = source.resultDetail;
        target.viewerSeatNo = viewerSeatNo;
        target.botProfiles = TabletopBotProfile.copySnapshots(source.botProfiles, "POKER", botSeatNos(source));
        target.communityCards = source.communityCards.stream().map(this::copyCard).collect(Collectors.toList());
        target.winners = new ArrayList<>(source.winners);
        target.winningCardIds = new ArrayList<>(source.winningCardIds);
        target.events = source.events.stream().map(this::copyEvent).collect(Collectors.toList());

        boolean reveal = "SHOWDOWN".equals(source.phase) || "HAND_FINISHED".equals(source.phase) || "FINISHED".equals(source.phase);
        for (PlayerState player : source.players) {
            PlayerState next = copyPlayerPublic(player);
            if (Objects.equals(viewerSeatNo, player.seatNo) || (reveal && !player.folded)) {
                next.holeCards = player.holeCards.stream().map(this::copyCard).collect(Collectors.toList());
            }
            target.players.add(next);
        }

        PlayerState viewer = viewerSeatNo == null ? null : player(source, viewerSeatNo);
        if (viewer != null && isBettingPhase(source.phase) && source.activeSeatNo == viewer.seatNo) {
            int toCall = Math.max(0, source.currentBet - viewer.currentBet);
            target.callAmount = Math.min(toCall, viewer.chips);
            target.fixedBet = fixedBetAmount(source);
            target.availableActions = availableActions(source, viewer);
        } else if (viewer != null && "DRAW".equals(source.phase) && source.activeSeatNo == viewer.seatNo) {
            target.availableActions = List.of("DRAW_CARDS");
            target.maxDrawCards = source.maxDrawCards;
        }
        return target;
    }

    private void applyPreset(State state, TabletopGameVariant variant) {
        if ("FIVE_CARD_DRAW".equals(variant.getCode())) {
            state.initialChips = 200;
            state.ante = 2;
            state.smallBlind = 0;
            state.bigBlind = 4;
            state.maxHands = 25;
            state.maxDrawCards = 3;
        } else if ("SHORT".equals(variant.getCode())) {
            state.initialChips = 100;
            state.ante = 0;
            state.smallBlind = 1;
            state.bigBlind = 2;
            state.maxHands = 20;
            state.maxDrawCards = 0;
        } else if ("DEEP".equals(variant.getCode())) {
            state.initialChips = 500;
            state.ante = 0;
            state.smallBlind = 5;
            state.bigBlind = 10;
            state.maxHands = 40;
            state.maxDrawCards = 0;
        } else {
            state.initialChips = 200;
            state.ante = 0;
            state.smallBlind = 2;
            state.bigBlind = 4;
            state.maxHands = 30;
            state.maxDrawCards = 0;
        }
    }

    private void startNextHand(State state) {
        if (shouldFinishTournament(state)) {
            finishTournament(state);
            return;
        }
        state.handNo += 1;
        state.phase = "PREFLOP";
        state.communityCards = new ArrayList<>();
        state.deck = newDeck();
        Collections.shuffle(state.deck, new Random(System.nanoTime()));
        state.pot = 0;
        state.lastPot = 0;
        state.currentBet = 0;
        state.streetRaiseCount = 0;
        state.preflopAggressorSeatNo = 0;
        state.activeSeatNo = 0;
        state.smallBlindSeatNo = 0;
        state.bigBlindSeatNo = 0;
        state.winnerSeatNo = 0;
        state.resultTitle = "";
        state.resultDetail = "";
        state.winners = new ArrayList<>();
        state.winningCardIds = new ArrayList<>();
        state.actedSeatNos = new ArrayList<>();

        for (PlayerState player : state.players) {
            player.holeCards = new ArrayList<>();
            player.currentBet = 0;
            player.handContribution = 0;
            player.folded = false;
            player.allIn = false;
            player.dealer = false;
            player.smallBlind = false;
            player.bigBlind = false;
            player.handRankLabel = "";
            player.lastAction = "";
            player.lastActionAmount = 0;
            player.drawDone = false;
            player.drawCount = 0;
            player.winner = false;
        }

        List<PlayerState> activePlayers = chipPlayers(state);
        if (activePlayers.size() < 2) {
            finishTournament(state);
            return;
        }

        state.dealerSeatNo = state.dealerSeatNo == 0
                ? activePlayers.get(0).seatNo
                : nextChipSeat(state, state.dealerSeatNo);
        PlayerState dealer = player(state, state.dealerSeatNo);
        dealer.dealer = true;

        if (isFiveCardDraw(state)) {
            startFiveCardDrawHand(state, activePlayers);
            return;
        }

        if (activePlayers.size() == 2) {
            state.smallBlindSeatNo = state.dealerSeatNo;
            state.bigBlindSeatNo = nextChipSeat(state, state.smallBlindSeatNo);
        } else {
            state.smallBlindSeatNo = nextChipSeat(state, state.dealerSeatNo);
            state.bigBlindSeatNo = nextChipSeat(state, state.smallBlindSeatNo);
        }
        PlayerState small = player(state, state.smallBlindSeatNo);
        PlayerState big = player(state, state.bigBlindSeatNo);
        small.smallBlind = true;
        big.bigBlind = true;
        postBlind(state, small, state.smallBlind);
        small.lastAction = "SB";
        small.lastActionAmount = small.currentBet;
        postBlind(state, big, state.bigBlind);
        big.lastAction = "BB";
        big.lastActionAmount = big.currentBet;
        state.currentBet = Math.max(small.currentBet, big.currentBet);

        for (int round = 0; round < 2; round++) {
            for (PlayerState player : activePlayers) {
                player.holeCards.add(draw(state));
            }
        }
        state.activeSeatNo = nextActionSeat(state, state.bigBlindSeatNo);
        addEvent(state, "HAND_STARTED", state.dealerSeatNo, state.handNo + "번째 핸드가 시작됐습니다.");
        if (state.activeSeatNo == 0) {
            advanceStreetOrShowdown(state);
        }
    }

    private void startFiveCardDrawHand(State state, List<PlayerState> activePlayers) {
        state.phase = "OPENING_BET";
        for (PlayerState player : activePlayers) {
            if (state.ante > 0) {
                commitChips(state, player, state.ante);
            }
        }
        resetRoundBets(state);
        for (int round = 0; round < 5; round++) {
            for (PlayerState player : activePlayers) {
                player.holeCards.add(draw(state));
            }
        }
        state.activeSeatNo = nextActionSeat(state, state.dealerSeatNo);
        addEvent(state, "HAND_STARTED", state.dealerSeatNo, state.handNo + "번째 5장 드로우 핸드가 시작됐습니다.");
        if (state.activeSeatNo == 0) {
            startDrawPhase(state);
        }
    }

    private void applyBettingAction(State state, PlayerState player, String action, boolean bot) {
        int toCall = Math.max(0, state.currentBet - player.currentBet);
        state.actionSeq += 1;
        if ("FOLD".equals(action)) {
            player.folded = true;
            player.lastAction = "FOLD";
            player.lastActionAmount = 0;
            state.actedSeatNos.add(player.seatNo);
            addEvent(state, "FOLD", player.seatNo, playerName(player) + " 폴드");
            return;
        }
        if ("CHECK".equals(action)) {
            if (toCall > 0) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            player.lastAction = "CHECK";
            player.lastActionAmount = 0;
            state.actedSeatNos.add(player.seatNo);
            addEvent(state, "CHECK", player.seatNo, playerName(player) + " 체크");
            return;
        }
        if ("CALL".equals(action)) {
            if (toCall <= 0) {
                player.lastAction = "CHECK";
                player.lastActionAmount = 0;
                state.actedSeatNos.add(player.seatNo);
                addEvent(state, "CHECK", player.seatNo, playerName(player) + " 체크");
                return;
            }
            int paid = commitChips(state, player, toCall);
            player.lastAction = player.allIn ? "ALL_IN" : "CALL";
            player.lastActionAmount = paid;
            state.actedSeatNos.add(player.seatNo);
            addEvent(state, player.allIn ? "ALL_IN" : "CALL", player.seatNo, playerName(player) + " " + paid + "칩 콜");
            return;
        }
        if ("RAISE".equals(action)) {
            int raiseTo = state.currentBet + fixedBetAmount(state);
            int needed = raiseTo - player.currentBet;
            if (needed <= toCall || needed > player.chips) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            commitChips(state, player, needed);
            state.currentBet = player.currentBet;
            state.streetRaiseCount += 1;
            if ("PREFLOP".equals(state.phase) || "OPENING_BET".equals(state.phase)) {
                state.preflopAggressorSeatNo = player.seatNo;
            }
            player.lastAction = player.allIn ? "ALL_IN" : "RAISE";
            player.lastActionAmount = needed;
            state.actedSeatNos = new ArrayList<>();
            state.actedSeatNos.add(player.seatNo);
            addEvent(state, bot ? "BOT_RAISE" : "RAISE", player.seatNo, playerName(player) + " +" + fixedBetAmount(state) + " 레이즈");
            return;
        }
        if ("ALL_IN".equals(action)) {
            if (player.chips <= 0) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            int before = player.currentBet;
            int paid = commitChips(state, player, player.chips);
            if (player.currentBet > state.currentBet) {
                state.currentBet = player.currentBet;
                state.streetRaiseCount += 1;
                if ("PREFLOP".equals(state.phase) || "OPENING_BET".equals(state.phase)) {
                    state.preflopAggressorSeatNo = player.seatNo;
                }
                state.actedSeatNos = new ArrayList<>();
            }
            player.lastAction = "ALL_IN";
            player.lastActionAmount = paid;
            state.actedSeatNos.add(player.seatNo);
            addEvent(state, "ALL_IN", player.seatNo, playerName(player) + " " + paid + "칩 올인");
            if (before == player.currentBet) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            return;
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    private void applyDrawAction(State state, PlayerState player, List<String> rawCardIds, boolean bot) {
        List<String> cardIds = rawCardIds == null ? List.of() : rawCardIds.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(id -> !id.isBlank())
                .collect(Collectors.toList());
        Set<String> uniqueIds = new HashSet<>(cardIds);
        if (uniqueIds.size() != cardIds.size() || cardIds.size() > state.maxDrawCards) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        List<Card> removed = new ArrayList<>();
        for (String cardId : cardIds) {
            Card card = removeHoleCard(player, cardId);
            if (card == null) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            removed.add(card);
        }
        for (int count = 0; count < removed.size(); count++) {
            player.holeCards.add(draw(state));
        }
        player.drawDone = true;
        player.drawCount = removed.size();
        player.lastAction = removed.isEmpty() ? "STAND_PAT" : "DRAW";
        player.lastActionAmount = removed.size();
        state.actionSeq += 1;
        addEvent(state, bot ? "BOT_DRAW" : "DRAW_CARDS", player.seatNo,
                playerName(player) + (removed.isEmpty() ? " 교체 없이 유지" : " " + removed.size() + "장 교체"));

        state.activeSeatNo = nextDrawSeat(state, player.seatNo);
        if (state.activeSeatNo == 0) {
            startFinalBetOrShowdown(state);
        }
    }

    private void afterAction(State state) {
        if (remainingContenders(state).size() == 1) {
            awardFoldedPot(state);
            return;
        }
        if (bettingComplete(state)) {
            advanceStreetOrShowdown(state);
            return;
        }
        state.activeSeatNo = nextActionSeat(state, state.activeSeatNo);
        if (state.activeSeatNo == 0) {
            advanceStreetOrShowdown(state);
        }
    }

    private void playBots(State state) {
        int guard = 0;
        while (guard++ < 200 && (isBettingPhase(state.phase) || "DRAW".equals(state.phase))) {
            PlayerState active = player(state, state.activeSeatNo);
            if (active == null || !active.bot || active.folded) {
                break;
            }
            if ("DRAW".equals(state.phase)) {
                applyDrawAction(state, active, drawCardIdsForBot(state, active), true);
            } else {
                if (active.allIn) {
                    break;
                }
                applyBettingAction(state, active, chooseBotAction(state, active), true);
                afterAction(state);
            }
        }
    }

    String chooseBotAction(State state, PlayerState bot) {
        int toCall = Math.max(0, state.currentBet - bot.currentBet);
        int fixedStep = fixedBetAmount(state);
        boolean canRaise = toCall + fixedStep < bot.chips;
        int strength = botHandStrength(state, bot);
        TabletopBotProfile profile = TabletopBotProfile.forSeat("POKER", bot.seatNo);
        int noise = botDecisionNoise(state, bot);
        int contenders = Math.max(1, remainingContenders(state).size());
        int streetRaises = Math.max(0, state.streetRaiseCount);
        boolean raiseCapped = streetRaises >= 3;
        int positionShift = botPositionShift(state, bot, contenders);
        int boardDanger = boardTextureDanger(state, bot, strength);
        int drawReadShift = fiveCardDrawOpponentRead(state, bot, strength);
        int adjustedStrength = clamp(
                strength + pokerPatienceShift(profile) + positionShift - boardDanger + drawReadShift + noise,
                0,
                100
        );
        int drawScore = botDrawPotentialScore(state, bot);
        int potOdds = toCall <= 0 ? 0 : toCall * 100 / Math.max(1, state.pot + toCall);
        int stackPressure = toCall <= 0 ? 0 : toCall * 100 / Math.max(1, bot.chips + toCall);
        int callLine = pokerCallLine(profile) + potOdds + stackPressure / 2;
        int raiseLine = pokerRaiseLine(profile)
                - (state.communityCards.size() >= 4 ? 4 : 0)
                + streetRaises * 12;
        boolean opponentStoodPat = isFiveCardDraw(state) && "FINAL_BET".equals(state.phase) && hasOpponentStoodPat(state, bot);
        int bluffChance = opponentStoodPat
                ? 0
                : pokerBluffChance(profile) + (contenders <= 2 ? 4 : 0) + (bot.dealer ? 2 : 0);

        // 숏스택 승부수 올인: 유효 스택이 4BB 이하이거나 레이즈 후 칩이 남지 않는 강패는 과감히 올인한다.
        boolean shortStack = bot.chips > 0 && (bot.chips <= Math.max(state.bigBlind * 4, toCall + fixedStep));
        if (shortStack && bot.chips > toCall) {
            int shoveLine = contenders <= 2 ? 62 : 70;
            if (adjustedStrength >= shoveLine) {
                return "ALL_IN";
            }
        }
        // 일반 스택에서도 칩이 레이즈 단위보다 살짝 모자란 몬스터 핸드라면 올인으로 마무리한다.
        if (!canRaise && bot.chips > toCall && !raiseCapped && adjustedStrength >= raiseLine) {
            return "ALL_IN";
        }

        if (toCall == 0) {
            if (canRaise && !raiseCapped) {
                boolean isCbetSpot = state.preflopAggressorSeatNo == bot.seatNo
                        && "FLOP".equals(state.phase)
                        && contenders <= 2
                        && boardDanger <= 4
                        && adjustedStrength >= 50;
                if (adjustedStrength >= raiseLine || isCbetSpot || (!opponentStoodPat && noise < bluffChance)) {
                    return "RAISE";
                }
            }
            return "CHECK";
        }
        if (canRaise && !raiseCapped && adjustedStrength >= raiseLine + Math.max(0, potOdds - 18)) {
            return "RAISE";
        }
        if (adjustedStrength >= callLine) {
            return "CALL";
        }
        if (drawScore >= 14 && potOdds <= 34 && adjustedStrength >= callLine - 10 - drawScore / 2) {
            return "CALL";
        }
        if (canRaise && !raiseCapped && !opponentStoodPat && adjustedStrength >= callLine - 6 && noise < pokerSemiBluffChance(profile) && drawScore >= 10) {
            return "RAISE";
        }
        return "FOLD";
    }

    private int botPositionShift(State state, PlayerState bot, int contenders) {
        if (contenders <= 2) {
            return bot.dealer ? 3 : 0;
        }
        if (bot.dealer) {
            return 5;
        }
        if (bot.smallBlind || bot.bigBlind) {
            return -2;
        }
        return 0;
    }

    private int boardTextureDanger(State state, PlayerState bot, int strength) {
        if (isFiveCardDraw(state) || state.communityCards.size() < 3) {
            return 0;
        }
        // 투페어 이상 완성 족보는 보드 위협 패널티를 줄이고, 원페어 이하 취약 핸드만 경계한다.
        if (strength >= 60) {
            return 0;
        }
        int danger = 0;
        Map<String, Long> suitCounts = state.communityCards.stream()
                .collect(Collectors.groupingBy(card -> card.suit, Collectors.counting()));
        long maxSuit = suitCounts.values().stream().mapToLong(Long::longValue).max().orElse(0);
        if (maxSuit >= 4) {
            danger += 8;
        } else if (maxSuit == 3) {
            danger += 4;
        }
        Map<Integer, Long> valueCounts = state.communityCards.stream()
                .collect(Collectors.groupingBy(card -> card.value, Collectors.counting()));
        if (valueCounts.values().stream().anyMatch(c -> c >= 2)) {
            danger += 4;
        }
        if (straightDrawPotential(state.communityCards, state.communityCards.size()) >= 9) {
            danger += 4;
        }
        return Math.min(12, danger);
    }

    private boolean hasOpponentStoodPat(State state, PlayerState bot) {
        return state.players.stream()
                .anyMatch(p -> p.seatNo != bot.seatNo && !p.folded && p.drawDone && p.drawCount == 0);
    }

    private int fiveCardDrawOpponentRead(State state, PlayerState bot, int strength) {
        if (!isFiveCardDraw(state) || !"FINAL_BET".equals(state.phase)) {
            return 0;
        }
        List<PlayerState> opponents = state.players.stream()
                .filter(p -> p.seatNo != bot.seatNo && !p.folded && p.drawDone)
                .collect(Collectors.toList());
        if (opponents.isEmpty()) {
            return 0;
        }
        boolean anyStandPat = opponents.stream().anyMatch(p -> p.drawCount == 0);
        if (anyStandPat && strength < 74) {
            return -14;
        }
        boolean allDrewMany = opponents.stream().allMatch(p -> p.drawCount >= 2);
        if (allDrewMany && strength >= 52) {
            return 6;
        }
        return 0;
    }

    private String pokerBotStyleLabel(TabletopBotProfile profile) {
        if (profile == null) return "밸런스·리더";
        if (profile.riskTolerance >= 0.70) return "공격·블러퍼";
        if (profile.patience >= 0.70) return "타이트·전략형";
        if (profile.opportunism >= 0.70) return "기회·압박형";
        return "밸런스·리더";
    }

    private int pokerPatienceShift(TabletopBotProfile profile) {
        return (int) Math.round((profile.patience - 0.55) * 16.0 - profile.riskTolerance * 2.0);
    }

    private int pokerCallLine(TabletopBotProfile profile) {
        return clamp(34 + (int) Math.round(profile.patience * 12.0 - profile.riskTolerance * 8.0), 28, 46);
    }

    private int pokerRaiseLine(TabletopBotProfile profile) {
        return clamp(74 + (int) Math.round(profile.patience * 8.0 - profile.opportunism * 10.0 - profile.riskTolerance * 7.0), 64, 82);
    }

    private int pokerBluffChance(TabletopBotProfile profile) {
        return clamp(3 + (int) Math.round(profile.riskTolerance * 5.0 + profile.opportunism * 5.0 - profile.patience * 4.0), 1, 14);
    }

    private int pokerSemiBluffChance(TabletopBotProfile profile) {
        return clamp(7 + (int) Math.round(profile.opportunism * 8.0 + profile.riskTolerance * 5.0 - profile.patience * 3.0), 5, 20);
    }

    private int botHandStrength(State state, PlayerState bot) {
        if (isFiveCardDraw(state)) {
            HandValue value = bestHand(bot.holeCards);
            int made = madeHandScore(value);
            return clamp(made + fiveCardDrawPotential(bot), 0, 100);
        }
        if (state.communityCards.isEmpty()) {
            return preflopStrengthScore(bot);
        }
        HandValue value = bestHand(visibleCards(bot, state.communityCards));
        int score = madeHandScore(value);
        if (state.communityCards.size() < 5) {
            score += drawPotential(visibleCards(bot, state.communityCards), state.communityCards.size());
        }
        return clamp(score, 0, 100);
    }

    private void advanceStreetOrShowdown(State state) {
        if (remainingContenders(state).size() == 1) {
            awardFoldedPot(state);
            return;
        }
        if (isFiveCardDraw(state)) {
            advanceDrawPoker(state);
            return;
        }
        if (allContendersAllIn(state)) {
            while (!"RIVER".equals(state.phase)) {
                dealNextStreet(state);
            }
            showdown(state);
            return;
        }
        if ("PREFLOP".equals(state.phase) || "FLOP".equals(state.phase) || "TURN".equals(state.phase)) {
            dealNextStreet(state);
            state.activeSeatNo = nextActionSeat(state, state.dealerSeatNo);
            if (state.activeSeatNo == 0) {
                showdown(state);
            }
            return;
        }
        showdown(state);
    }

    private void advanceDrawPoker(State state) {
        if ("OPENING_BET".equals(state.phase)) {
            startDrawPhase(state);
            return;
        }
        if ("FINAL_BET".equals(state.phase)) {
            showdown(state);
            return;
        }
        if ("DRAW".equals(state.phase)) {
            startFinalBetOrShowdown(state);
        }
    }

    private void startDrawPhase(State state) {
        resetRoundBets(state);
        state.phase = "DRAW";
        for (PlayerState player : state.players) {
            player.drawDone = player.folded || player.holeCards.isEmpty();
            player.drawCount = 0;
        }
        state.activeSeatNo = nextDrawSeat(state, state.dealerSeatNo);
        addEvent(state, "DRAW_STARTED", state.activeSeatNo, "카드 교체 단계가 시작됐습니다.");
        if (state.activeSeatNo == 0) {
            startFinalBetOrShowdown(state);
        }
    }

    private void startFinalBetOrShowdown(State state) {
        if (remainingContenders(state).size() == 1) {
            awardFoldedPot(state);
            return;
        }
        resetRoundBets(state);
        if (allContendersAllIn(state)) {
            showdown(state);
            return;
        }
        state.phase = "FINAL_BET";
        state.activeSeatNo = nextActionSeat(state, state.dealerSeatNo);
        addEvent(state, "FINAL_BET", state.activeSeatNo, "마지막 베팅이 시작됐습니다.");
        if (state.activeSeatNo == 0) {
            showdown(state);
        }
    }

    private void dealNextStreet(State state) {
        resetRoundBets(state);
        if ("PREFLOP".equals(state.phase)) {
            state.phase = "FLOP";
            state.communityCards.add(draw(state));
            state.communityCards.add(draw(state));
            state.communityCards.add(draw(state));
            addEvent(state, "FLOP", 0, "플롭 3장이 공개됐습니다.");
        } else if ("FLOP".equals(state.phase)) {
            state.phase = "TURN";
            state.communityCards.add(draw(state));
            addEvent(state, "TURN", 0, "턴 카드가 공개됐습니다.");
        } else if ("TURN".equals(state.phase)) {
            state.phase = "RIVER";
            state.communityCards.add(draw(state));
            addEvent(state, "RIVER", 0, "리버 카드가 공개됐습니다.");
        }
    }

    private void resetRoundBets(State state) {
        for (PlayerState player : state.players) {
            player.currentBet = 0;
            if (!player.folded && !player.allIn) {
                player.lastAction = "";
                player.lastActionAmount = 0;
            }
        }
        state.currentBet = 0;
        state.streetRaiseCount = 0;
        state.actedSeatNos = new ArrayList<>();
    }

    private void showdown(State state) {
        state.phase = "HAND_FINISHED";
        state.activeSeatNo = 0;
        Map<PlayerState, HandValue> values = new LinkedHashMap<>();
        for (PlayerState player : remainingContenders(state)) {
            HandValue value = bestHand(showdownCards(state, player));
            player.handRankLabel = value.label;
            values.put(player, value);
        }
        HandValue best = values.values().stream().max(HandValue::compareTo).orElseThrow();
        List<PlayerState> winners = payShowdownPots(state, values);
        HandValue winningHand = winners.stream()
                .map(values::get)
                .filter(Objects::nonNull)
                .max(HandValue::compareTo)
                .orElse(best);
        state.winningCardIds = new ArrayList<>(winningHand.cardIds);
        state.resultTitle = winnerText(winners, best.label);
        state.resultDetail = showdownResultDetail(state, winners, best.label);
        addEvent(state, "SHOWDOWN", winners.isEmpty() ? 0 : winners.get(0).seatNo, state.resultDetail);
        finishIfNeededAfterHand(state);
    }

    private void awardFoldedPot(State state) {
        PlayerState winner = remainingContenders(state).get(0);
        payWinners(state, List.of(winner));
        state.phase = "HAND_FINISHED";
        state.activeSeatNo = 0;
        state.resultTitle = playerName(winner) + " 승리";
        state.resultDetail = playerName(winner) + "님이 남은 상대의 폴드로 팟 " + state.lastPot + "칩을 가져갔습니다.";
        addEvent(state, "POT_AWARDED", winner.seatNo, state.resultDetail);
        finishIfNeededAfterHand(state);
    }

    private void payWinners(State state, List<PlayerState> winners) {
        state.lastPot = state.pot;
        int share = winners.isEmpty() ? 0 : state.pot / winners.size();
        int remainder = winners.isEmpty() ? 0 : state.pot % winners.size();
        state.winners = new ArrayList<>();
        state.winnerSeatNo = winners.isEmpty() ? 0 : winners.get(0).seatNo;
        for (int index = 0; index < winners.size(); index++) {
            PlayerState winner = winners.get(index);
            winner.chips += share + (index == 0 ? remainder : 0);
            winner.winner = true;
            state.winners.add(winner.seatNo);
        }
        state.pot = 0;
    }

    private List<PlayerState> payShowdownPots(State state, Map<PlayerState, HandValue> values) {
        state.lastPot = state.pot;
        state.winners = new ArrayList<>();
        state.winnerSeatNo = 0;
        List<Integer> levels = state.players.stream()
                .map(player -> player.handContribution)
                .filter(amount -> amount > 0)
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        int previous = 0;
        for (int level : levels) {
            int slice = level - previous;
            if (slice <= 0) continue;
            List<PlayerState> contributors = state.players.stream()
                    .filter(player -> player.handContribution >= level)
                    .collect(Collectors.toList());
            int potAmount = slice * contributors.size();
            List<PlayerState> eligible = contributors.stream()
                    .filter(player -> !player.folded && values.containsKey(player))
                    .collect(Collectors.toList());
            if (eligible.isEmpty()) {
                previous = level;
                continue;
            }
            HandValue best = eligible.stream().map(values::get).max(HandValue::compareTo).orElseThrow();
            List<PlayerState> winners = eligible.stream()
                    .filter(player -> values.get(player).compareTo(best) == 0)
                    .sorted(Comparator.comparingInt(player -> player.seatNo))
                    .collect(Collectors.toList());
            int share = potAmount / winners.size();
            int remainder = potAmount % winners.size();
            for (int index = 0; index < winners.size(); index++) {
                PlayerState winner = winners.get(index);
                winner.chips += share + (index == 0 ? remainder : 0);
                winner.winner = true;
                if (!state.winners.contains(winner.seatNo)) {
                    state.winners.add(winner.seatNo);
                }
                if (state.winnerSeatNo == 0) {
                    state.winnerSeatNo = winner.seatNo;
                }
            }
            previous = level;
        }
        state.pot = 0;
        return state.players.stream()
                .filter(player -> state.winners.contains(player.seatNo))
                .sorted(Comparator.comparingInt(player -> player.seatNo))
                .collect(Collectors.toList());
    }

    private void finishIfNeededAfterHand(State state) {
        if (shouldFinishTournament(state)) {
            finishTournament(state);
        }
    }

    private boolean shouldFinishTournament(State state) {
        long alive = state.players.stream().filter(player -> player.chips > 0).count();
        boolean humanAlive = state.players.stream().anyMatch(player -> !player.bot && player.chips > 0);
        return alive <= 1 || state.handNo >= state.maxHands || !humanAlive;
    }

    private void finishTournament(State state) {
        state.phase = "FINISHED";
        state.activeSeatNo = 0;
        PlayerState winner = state.players.stream()
                .max(Comparator.comparingInt(player -> player.chips))
                .orElse(null);
        if (winner != null) {
            state.winnerSeatNo = winner.seatNo;
            winner.winner = true;
            state.resultTitle = playerName(winner) + " 최종 승리";
            state.resultDetail = playerName(winner) + "님이 " + winner.chips + "칩으로 가장 많은 칩을 보유해 최종 승리했습니다.";
            addEvent(state, "GAME_FINISHED", winner.seatNo, state.resultDetail);
        }
    }

    private boolean bettingComplete(State state) {
        List<PlayerState> contenders = remainingContenders(state);
        for (PlayerState player : contenders) {
            if (player.allIn || player.chips == 0) {
                continue;
            }
            if (player.currentBet != state.currentBet) {
                return false;
            }
            if (!state.actedSeatNos.contains(player.seatNo)) {
                return false;
            }
        }
        return true;
    }

    private boolean allContendersAllIn(State state) {
        return remainingContenders(state).stream().noneMatch(player -> !player.allIn && player.chips > 0);
    }

    private List<PlayerState> remainingContenders(State state) {
        return state.players.stream()
                .filter(player -> !player.folded && !player.holeCards.isEmpty())
                .collect(Collectors.toList());
    }

    private List<PlayerState> chipPlayers(State state) {
        return state.players.stream()
                .filter(player -> player.chips > 0)
                .collect(Collectors.toList());
    }

    private int nextChipSeat(State state, int fromSeatNo) {
        int seat = fromSeatNo;
        for (int count = 0; count < state.players.size(); count++) {
            seat = seat % state.players.size() + 1;
            PlayerState player = player(state, seat);
            if (player != null && player.chips > 0) {
                return seat;
            }
        }
        return 0;
    }

    private int nextActionSeat(State state, int fromSeatNo) {
        int seat = fromSeatNo <= 0 ? state.dealerSeatNo : fromSeatNo;
        for (int count = 0; count < state.players.size(); count++) {
            seat = seat % state.players.size() + 1;
            PlayerState player = player(state, seat);
            if (player != null && !player.folded && !player.allIn && player.chips > 0 && !player.holeCards.isEmpty()) {
                return seat;
            }
        }
        return 0;
    }

    private int nextDrawSeat(State state, int fromSeatNo) {
        int seat = fromSeatNo <= 0 ? state.dealerSeatNo : fromSeatNo;
        for (int count = 0; count < state.players.size(); count++) {
            seat = seat % state.players.size() + 1;
            PlayerState player = player(state, seat);
            if (player != null && !player.folded && !player.drawDone && !player.holeCards.isEmpty()) {
                return seat;
            }
        }
        return 0;
    }

    private int commitChips(State state, PlayerState player, int amount) {
        int paid = Math.min(Math.max(0, amount), player.chips);
        player.chips -= paid;
        player.currentBet += paid;
        player.handContribution += paid;
        state.pot += paid;
        if (player.chips == 0) {
            player.allIn = true;
        }
        return paid;
    }

    private void postBlind(State state, PlayerState player, int amount) {
        commitChips(state, player, amount);
    }

    private int fixedBetAmount(State state) {
        return ("TURN".equals(state.phase) || "RIVER".equals(state.phase)) ? state.bigBlind * 2 : state.bigBlind;
    }

    private List<String> availableActions(State state, PlayerState player) {
        int toCall = Math.max(0, state.currentBet - player.currentBet);
        List<String> actions = new ArrayList<>();
        actions.add("FOLD");
        actions.add(toCall == 0 ? "CHECK" : "CALL");
        if (player.chips > toCall + fixedBetAmount(state)) {
            actions.add("RAISE");
        }
        if (player.chips > 0) {
            actions.add("ALL_IN");
        }
        return actions;
    }

    private String normalizeAction(String actionType) {
        if ("CHECK_CALL".equals(actionType)) return "CALL";
        if ("BET".equals(actionType)) return "RAISE";
        return actionType;
    }

    private PlayerState player(State state, int seatNo) {
        return state.players.stream()
                .filter(player -> player.seatNo == seatNo)
                .findFirst()
                .orElse(null);
    }

    private String playerName(PlayerState player) {
        return player.name == null || player.name.isBlank() ? "좌석 " + player.seatNo : player.name;
    }

    private List<Card> newDeck() {
        List<Card> deck = new ArrayList<>();
        for (String suit : SUITS) {
            for (int value = 2; value <= 14; value++) {
                Card card = new Card();
                card.value = value;
                card.rank = rankLabel(value);
                card.suit = suit;
                card.id = card.rank + "-" + suit;
                deck.add(card);
            }
        }
        return deck;
    }

    private Card draw(State state) {
        if (state.deck.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return state.deck.remove(state.deck.size() - 1);
    }

    private List<Card> visibleCards(PlayerState player, List<Card> communityCards) {
        List<Card> cards = new ArrayList<>(player.holeCards);
        cards.addAll(communityCards);
        return cards;
    }

    private List<Card> showdownCards(State state, PlayerState player) {
        return isFiveCardDraw(state) ? new ArrayList<>(player.holeCards) : visibleCards(player, state.communityCards);
    }

    private Card removeHoleCard(PlayerState player, String cardId) {
        for (int index = 0; index < player.holeCards.size(); index++) {
            if (Objects.equals(player.holeCards.get(index).id, cardId)) {
                return player.holeCards.remove(index);
            }
        }
        return null;
    }

    private List<String> drawCardIdsForBot(State state, PlayerState player) {
        if (player.holeCards.size() < 5) {
            return List.of();
        }
        HandValue current = bestHand(player.holeCards);
        if (current.category >= 4) {
            return List.of();
        }
        int maxDraw = Math.max(0, state.maxDrawCards <= 0 ? 3 : state.maxDrawCards);

        Map<Integer, Long> counts = player.holeCards.stream()
                .collect(Collectors.groupingBy(card -> card.value, Collectors.counting()));
        Set<Integer> keepRanks = counts.entrySet().stream()
                .filter(entry -> entry.getValue() >= 2)
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());
        if (!keepRanks.isEmpty()) {
            return player.holeCards.stream()
                    .filter(card -> !keepRanks.contains(card.value))
                    .sorted(Comparator.comparingInt(card -> card.value))
                    .limit(maxDraw)
                    .map(card -> card.id)
                    .collect(Collectors.toList());
        }

        Map<String, Long> suitCounts = player.holeCards.stream()
                .collect(Collectors.groupingBy(card -> card.suit, Collectors.counting()));
        String fourFlushSuit = suitCounts.entrySet().stream()
                .filter(entry -> entry.getValue() >= 4)
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
        if (fourFlushSuit != null) {
            return player.holeCards.stream()
                    .filter(card -> !Objects.equals(card.suit, fourFlushSuit))
                    .limit(maxDraw)
                    .map(card -> card.id)
                    .collect(Collectors.toList());
        }

        Set<Integer> straightKeepValues = bestStraightDrawValues(player.holeCards);
        if (straightKeepValues.size() >= 4) {
            return player.holeCards.stream()
                    .filter(card -> !straightKeepValues.contains(card.value) && !(card.value == 14 && straightKeepValues.contains(1)))
                    .sorted(Comparator.comparingInt(card -> card.value))
                    .limit(maxDraw)
                    .map(card -> card.id)
                    .collect(Collectors.toList());
        }

        String threeFlushSuit = suitCounts.entrySet().stream()
                .filter(entry -> entry.getValue() == 3)
                .map(Map.Entry::getKey)
                .max(Comparator.comparingInt(suit -> player.holeCards.stream()
                        .filter(card -> Objects.equals(card.suit, suit))
                        .mapToInt(card -> card.value)
                        .max()
                        .orElse(0)))
                .orElse(null);
        if (threeFlushSuit != null && shouldKeepThreeFlush(player, threeFlushSuit)) {
            return player.holeCards.stream()
                    .filter(card -> !Objects.equals(card.suit, threeFlushSuit))
                    .sorted(Comparator.comparingInt(card -> card.value))
                    .limit(maxDraw)
                    .map(card -> card.id)
                    .collect(Collectors.toList());
        }

        return player.holeCards.stream()
                .sorted(Comparator.comparingInt(card -> card.value))
                .limit(maxDraw)
                .map(card -> card.id)
                .collect(Collectors.toList());
    }

    private Set<Integer> bestStraightDrawValues(List<Card> cards) {
        Set<Integer> values = cards.stream()
                .map(card -> card.value)
                .filter(value -> value > 0)
                .collect(Collectors.toSet());
        if (values.contains(14)) {
            values.add(1);
        }
        Set<Integer> best = new HashSet<>();
        int bestScore = 0;
        for (int start = 1; start <= 10; start++) {
            Set<Integer> present = new HashSet<>();
            for (int value = start; value < start + 5; value++) {
                if (values.contains(value)) {
                    present.add(value);
                }
            }
            boolean openEnded = present.contains(start + 1) && present.contains(start + 2) && present.contains(start + 3)
                    && (start > 1 || start + 4 < 14);
            int high = start + 4 == 5 && present.contains(1) ? 5 : start + 4;
            int score = present.size() * 10 + (openEnded ? 3 : 0) + high;
            if (present.size() >= 4 && score > bestScore) {
                bestScore = score;
                best = present;
            }
        }
        if (best.contains(1)) {
            best.add(14);
        }
        return best;
    }

    private boolean shouldKeepThreeFlush(PlayerState player, String suit) {
        List<Card> suited = player.holeCards.stream()
                .filter(card -> Objects.equals(card.suit, suit))
                .collect(Collectors.toList());
        int highCards = (int) suited.stream().filter(card -> card.value >= 11).count();
        return highCards >= 2 || straightDrawPotential(suited, 0) >= 5;
    }

    private int madeHandScore(HandValue value) {
        if (value == null) return 0;
        int topRank = value.ranks.isEmpty() ? 0 : value.ranks.get(0);
        if (value.category == 8) return 100;
        if (value.category == 7) return 96;
        if (value.category == 6) return 90;
        if (value.category == 5) return 82;
        if (value.category == 4) return 76;
        if (value.category == 3) return 66 + Math.min(8, Math.max(0, topRank - 8));
        if (value.category == 2) return 54 + Math.min(8, Math.max(0, topRank - 8));
        if (value.category == 1) return 38 + Math.min(12, Math.max(0, topRank - 2));
        return 16 + Math.min(18, Math.max(0, topRank - 2));
    }

    private int fiveCardDrawPotential(PlayerState player) {
        if (player.holeCards.size() < 5) return 0;
        int potential = drawPotential(player.holeCards, 0);
        Map<Integer, Long> counts = player.holeCards.stream()
                .collect(Collectors.groupingBy(card -> card.value, Collectors.counting()));
        if (counts.containsValue(2L)) {
            potential += 10;
        }
        return Math.min(24, potential);
    }

    private int drawPotential(List<Card> cards, int communityCount) {
        if (cards.isEmpty()) return 0;
        int potential = 0;
        Map<String, Long> suitCounts = cards.stream()
                .collect(Collectors.groupingBy(card -> card.suit, Collectors.counting()));
        long maxSuitCount = suitCounts.values().stream().mapToLong(Long::longValue).max().orElse(0);
        if (maxSuitCount >= 4) {
            potential += communityCount >= 4 ? 10 : 16;
        } else if (maxSuitCount == 3 && communityCount <= 3) {
            potential += 5;
        }
        potential += straightDrawPotential(cards, communityCount);
        return potential;
    }

    private int straightDrawPotential(List<Card> cards, int communityCount) {
        Set<Integer> values = cards.stream()
                .map(card -> card.value)
                .filter(value -> value > 0)
                .collect(Collectors.toSet());
        if (values.contains(14)) {
            values.add(1);
        }
        int bestRun = 0;
        boolean openEnded = false;
        for (int start = 1; start <= 10; start++) {
            int present = 0;
            for (int value = start; value < start + 5; value++) {
                if (values.contains(value)) {
                    present += 1;
                }
            }
            if (present > bestRun) {
                bestRun = present;
                openEnded = values.contains(start + 1) && values.contains(start + 2) && values.contains(start + 3)
                        && (start > 1 || start + 4 < 14);
            }
        }
        if (bestRun >= 4) {
            return openEnded || communityCount <= 3 ? 14 : 9;
        }
        if (bestRun == 3 && communityCount <= 3) {
            return 5;
        }
        return 0;
    }

    private int botDrawPotentialScore(State state, PlayerState bot) {
        if (isFiveCardDraw(state)) {
            return fiveCardDrawPotential(bot);
        }
        return !state.communityCards.isEmpty()
                && state.communityCards.size() < 5
                ? drawPotential(visibleCards(bot, state.communityCards), state.communityCards.size())
                : 0;
    }

    private int preflopStrengthScore(PlayerState player) {
        if (player.holeCards.size() < 2) return 0;
        Card a = player.holeCards.get(0);
        Card b = player.holeCards.get(1);
        int high = Math.max(a.value, b.value);
        int low = Math.min(a.value, b.value);
        if (a.value == b.value) {
            return high >= 10 ? 88 + (high - 10) * 2 : 66 + high;
        }
        int score = high >= 14 ? 58 : high >= 13 ? 52 : high >= 12 ? 46 : high >= 10 ? 38 : 24;
        score += Math.max(0, low - 7) * 3;
        if (a.suit.equals(b.suit)) score += 7;
        int gap = Math.abs(a.value - b.value);
        if (gap == 1) score += 8;
        else if (gap == 2) score += 4;
        else if (gap >= 5) score -= 8;
        if (low <= 7 && high <= 11) score -= 10;
        return clamp(score, 0, 100);
    }

    private int botDecisionNoise(State state, PlayerState bot) {
        int hash = Objects.hash(
                state.handNo,
                state.phase,
                bot.seatNo,
                bot.chips,
                bot.currentBet,
                state.currentBet,
                state.pot,
                cardFingerprint(bot.holeCards),
                cardFingerprint(state.communityCards)
        );
        return Math.floorMod(hash, 17) - 8;
    }

    private String cardFingerprint(List<Card> cards) {
        return cards.stream()
                .map(card -> card.id == null ? card.rank + "-" + card.suit : card.id)
                .collect(Collectors.joining("|"));
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    HandValue bestHand(List<Card> cards) {
        if (cards.size() < 5) {
            return new HandValue(0, List.of(), "하이카드");
        }
        HandValue best = null;
        for (int a = 0; a < cards.size() - 4; a++) {
            for (int b = a + 1; b < cards.size() - 3; b++) {
                for (int c = b + 1; c < cards.size() - 2; c++) {
                    for (int d = c + 1; d < cards.size() - 1; d++) {
                        for (int e = d + 1; e < cards.size(); e++) {
                            HandValue value = evaluateFive(List.of(cards.get(a), cards.get(b), cards.get(c), cards.get(d), cards.get(e)));
                            if (best == null || value.compareTo(best) > 0) {
                                best = value;
                            }
                        }
                    }
                }
            }
        }
        return best;
    }

    private HandValue evaluateFive(List<Card> cards) {
        List<String> cardIds = cards.stream()
                .map(card -> card.id == null ? card.rank + "-" + card.suit : card.id)
                .collect(Collectors.toList());
        Map<Integer, Integer> counts = new HashMap<>();
        for (Card card : cards) {
            counts.merge(card.value, 1, Integer::sum);
        }
        List<Integer> valuesDesc = counts.keySet().stream().sorted(Comparator.reverseOrder()).collect(Collectors.toList());
        boolean flush = cards.stream().map(card -> card.suit).distinct().count() == 1;
        int straightHigh = straightHigh(valuesDesc);
        if (flush && straightHigh > 0) return new HandValue(8, List.of(straightHigh), "스트레이트 플러시", cardIds);

        List<Integer> fours = ranksWithCount(counts, 4);
        if (!fours.isEmpty()) {
            int four = fours.get(0);
            return new HandValue(7, List.of(four, highestExcept(valuesDesc, four)), "포카드", cardIds);
        }

        List<Integer> threes = ranksWithCount(counts, 3);
        List<Integer> pairs = ranksWithCount(counts, 2);
        if (!threes.isEmpty() && (!pairs.isEmpty() || threes.size() > 1)) {
            int three = threes.get(0);
            int pair = !pairs.isEmpty() ? pairs.get(0) : threes.get(1);
            return new HandValue(6, List.of(three, pair), "풀하우스", cardIds);
        }

        if (flush) return new HandValue(5, valuesDesc, "플러시", cardIds);
        if (straightHigh > 0) return new HandValue(4, List.of(straightHigh), "스트레이트", cardIds);
        if (!threes.isEmpty()) {
            int three = threes.get(0);
            List<Integer> kickers = valuesDesc.stream().filter(value -> value != three).limit(2).collect(Collectors.toList());
            List<Integer> ranks = new ArrayList<>(List.of(three));
            ranks.addAll(kickers);
            return new HandValue(3, ranks, "트리플", cardIds);
        }
        if (pairs.size() >= 2) {
            int highPair = pairs.get(0);
            int lowPair = pairs.get(1);
            return new HandValue(2, List.of(highPair, lowPair, highestExcept(valuesDesc, highPair, lowPair)), "투페어", cardIds);
        }
        if (pairs.size() == 1) {
            int pair = pairs.get(0);
            List<Integer> ranks = new ArrayList<>(List.of(pair));
            ranks.addAll(valuesDesc.stream().filter(value -> value != pair).limit(3).collect(Collectors.toList()));
            return new HandValue(1, ranks, "원페어", cardIds);
        }
        return new HandValue(0, valuesDesc, "하이카드", cardIds);
    }

    private List<Integer> ranksWithCount(Map<Integer, Integer> counts, int count) {
        return counts.entrySet().stream()
                .filter(entry -> entry.getValue() == count)
                .map(Map.Entry::getKey)
                .sorted(Comparator.reverseOrder())
                .collect(Collectors.toList());
    }

    private int straightHigh(List<Integer> valuesDesc) {
        List<Integer> values = new ArrayList<>(valuesDesc);
        if (values.contains(14)) {
            values.add(1);
        }
        for (int index = 0; index <= values.size() - 5; index++) {
            int start = values.get(index);
            boolean straight = true;
            for (int offset = 1; offset < 5; offset++) {
                if (!values.contains(start - offset)) {
                    straight = false;
                    break;
                }
            }
            if (straight) return start;
        }
        return 0;
    }

    private int highestExcept(List<Integer> valuesDesc, int... excluded) {
        List<Integer> excludedList = new ArrayList<>();
        for (int value : excluded) excludedList.add(value);
        return valuesDesc.stream().filter(value -> !excludedList.contains(value)).findFirst().orElse(0);
    }

    private String winnerText(List<PlayerState> winners, String label) {
        String names = winners.stream().map(this::playerName).collect(Collectors.joining(", "));
        return names + " " + label + " 승리";
    }

    private String showdownResultDetail(State state, List<PlayerState> winners, String label) {
        String names = winners.stream().map(this::playerName).collect(Collectors.joining(", "));
        if (winners.isEmpty()) {
            return "쇼다운 결과 승자를 확인하지 못했습니다.";
        }
        String potText = state.lastPot > 0 ? " 팟 " + state.lastPot + "칩" : " 팟";
        if (winners.size() == 1) {
            return names + "님이 쇼다운에서 " + label + " 족보로" + potText + "을 가져갔습니다.";
        }
        return names + "님이 쇼다운에서 같은 " + label + " 족보로" + potText + "을 나눠 가졌습니다.";
    }

    private boolean isBettingPhase(String phase) {
        return "PREFLOP".equals(phase) || "FLOP".equals(phase) || "TURN".equals(phase) || "RIVER".equals(phase)
                || "OPENING_BET".equals(phase) || "FINAL_BET".equals(phase);
    }

    private String modeFor(TabletopGameVariant variant) {
        return "FIVE_CARD_DRAW".equals(variant.getCode()) ? "FIVE_CARD_DRAW" : "TEXAS_HOLDEM";
    }

    private boolean isFiveCardDraw(State state) {
        return "FIVE_CARD_DRAW".equals(state.mode) || "FIVE_CARD_DRAW".equals(state.variantCode);
    }

    private List<Integer> botSeatNos(State state) {
        if (state == null || state.players == null) {
            return List.of();
        }
        return state.players.stream()
                .filter(player -> player.bot)
                .map(player -> player.seatNo)
                .collect(Collectors.toList());
    }

    private String rankLabel(int value) {
        if (value == 14) return "A";
        if (value == 13) return "K";
        if (value == 12) return "Q";
        if (value == 11) return "J";
        return String.valueOf(value);
    }

    private Card copyCard(Card source) {
        if (source == null) return null;
        Card target = new Card();
        target.id = source.id;
        target.rank = source.rank;
        target.suit = source.suit;
        target.value = source.value;
        return target;
    }

    private PlayerState copyPlayerPublic(PlayerState source) {
        PlayerState target = new PlayerState();
        target.seatNo = source.seatNo;
        target.name = source.name;
        target.bot = source.bot;
        target.chips = source.chips;
        target.currentBet = source.currentBet;
        target.handContribution = source.handContribution;
        target.folded = source.folded;
        target.allIn = source.allIn;
        target.dealer = source.dealer;
        target.smallBlind = source.smallBlind;
        target.bigBlind = source.bigBlind;
        target.winner = source.winner;
        target.handRankLabel = source.handRankLabel;
        target.lastAction = source.lastAction;
        target.lastActionAmount = source.lastActionAmount;
        target.botStyle = source.bot && (source.botStyle == null || source.botStyle.isBlank())
                ? pokerBotStyleLabel(TabletopBotProfile.forSeat("POKER", source.seatNo))
                : source.botStyle;
        target.holeCardCount = source.holeCards == null ? 0 : source.holeCards.size();
        target.drawDone = source.drawDone;
        target.drawCount = source.drawCount;
        return target;
    }

    private Event copyEvent(Event source) {
        Event target = new Event();
        target.eventNo = source.eventNo;
        target.eventType = source.eventType;
        target.seatNo = source.seatNo;
        target.message = source.message;
        return target;
    }

    private void addEvent(State state, String eventType, int seatNo, String message) {
        Event event = new Event();
        event.eventNo = state.events.size() + 1;
        event.eventType = eventType;
        event.seatNo = seatNo;
        event.message = message;
        state.events.add(event);
        if (state.events.size() > MAX_EVENTS) {
            state.events = new ArrayList<>(state.events.subList(state.events.size() - MAX_EVENTS, state.events.size()));
        }
    }

    public static class State {
        public String game;
        public String variantCode;
        public String variantName;
        public String mode;
        public int playerCount;
        public int humanCount;
        public int initialChips;
        public int ante;
        public int smallBlind;
        public int bigBlind;
        public int maxDrawCards;
        public int maxHands;
        public int handNo;
        public String phase;
        public int dealerSeatNo;
        public int smallBlindSeatNo;
        public int bigBlindSeatNo;
        public int activeSeatNo;
        public int currentBet;
        public int pot;
        public int lastPot;
        public int streetRaiseCount;
        public int actionSeq;
        public int preflopAggressorSeatNo;
        public int winnerSeatNo;
        public String resultTitle;
        public String resultDetail;
        public Integer viewerSeatNo;
        public Integer callAmount;
        public Integer fixedBet;
        public List<String> availableActions = new ArrayList<>();
        public List<TabletopBotProfile.Snapshot> botProfiles = new ArrayList<>();
        public List<Card> deck = new ArrayList<>();
        public List<Card> communityCards = new ArrayList<>();
        public List<PlayerState> players = new ArrayList<>();
        public List<Integer> winners = new ArrayList<>();
        public List<String> winningCardIds = new ArrayList<>();
        public List<Integer> actedSeatNos = new ArrayList<>();
        public List<Event> events = new ArrayList<>();
    }

    public static class PlayerState {
        public int seatNo;
        public String name;
        public boolean bot;
        public String botStyle;
        public int chips;
        public int currentBet;
        public int handContribution;
        public boolean folded;
        public boolean allIn;
        public boolean dealer;
        public boolean smallBlind;
        public boolean bigBlind;
        public boolean winner;
        public String handRankLabel;
        public String lastAction;
        public int lastActionAmount;
        public int holeCardCount;
        public boolean drawDone;
        public int drawCount;
        public List<Card> holeCards = new ArrayList<>();
    }

    public static class Card {
        public String id;
        public String rank;
        public String suit;
        public int value;
    }

    public static class Event {
        public int eventNo;
        public String eventType;
        public int seatNo;
        public String message;
    }

    static class HandValue implements Comparable<HandValue> {
        final int category;
        final List<Integer> ranks;
        final String label;
        final List<String> cardIds;

        HandValue(int category, List<Integer> ranks, String label) {
            this(category, ranks, label, List.of());
        }

        HandValue(int category, List<Integer> ranks, String label, List<String> cardIds) {
            this.category = category;
            this.ranks = ranks;
            this.label = label;
            this.cardIds = cardIds == null ? List.of() : List.copyOf(cardIds);
        }

        @Override
        public int compareTo(HandValue other) {
            if (category != other.category) {
                return Integer.compare(category, other.category);
            }
            int max = Math.max(ranks.size(), other.ranks.size());
            for (int index = 0; index < max; index++) {
                int left = index < ranks.size() ? ranks.get(index) : 0;
                int right = index < other.ranks.size() ? other.ranks.get(index) : 0;
                if (left != right) {
                    return Integer.compare(left, right);
                }
            }
            return 0;
        }
    }
}
