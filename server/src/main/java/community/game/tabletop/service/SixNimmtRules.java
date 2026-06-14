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
import java.util.List;
import java.util.Objects;
import java.util.Optional;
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
        takeRowAndPlace(state, index, state.pendingCard);
        state.pendingCard = null;
        state.activeSeatNo = 0;
        emitResolutionStep(state, resolutionStepSink);
        resolveRevealedCards(state, resolutionStepSink);
    }

    private void revealSelectedCards(State state) {
        state.revealQueue.clear();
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
            int penalty = rowPenalty(row.cards);
            takeRowAndPlace(state, rowIndex, played.card);
            addEvent(state, "TAKE_ROW", played.seatNo, played.card, List.of(rowIndex), penalty);
            return;
        }
        row.cards.add(played.card);
        addEvent(state, "PLACE_CARD", played.seatNo, played.card, List.of(rowIndex), 0);
    }

    private void takeRowAndPlace(State state, int rowIndex, Card card) {
        Row row = state.rows.get(rowIndex);
        int penalty = rowPenalty(row.cards);
        PlayerState player = player(state, card.seatNo);
        player.takenCards.addAll(copyCards(row.cards));
        player.roundPenalty += penalty;
        row.cards = new ArrayList<>(List.of(card));
        addEvent(state, "ROW_TAKEN", card.seatNo, card, List.of(rowIndex), penalty);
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
        for (PlayerState player : state.players) {
            player.totalPenalty += player.roundPenalty;
        }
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
        Card bestCard = player.hand.get(0);
        double bestScore = Double.MAX_VALUE;
        for (Card card : player.hand) {
            double score = projectedBotCardRisk(state, card, profile);
            score += profile.noise("six-card", state.turnNo, card.value) * 0.35;
            if (score < bestScore) {
                bestScore = score;
                bestCard = card;
            }
        }
        return bestCard;
    }

    private double projectedBotCardRisk(State state, Card card, TabletopBotProfile profile) {
        int rowIndex = bestRowIndex(state, card);
        if (rowIndex < 0) {
            int lowestPenalty = state.rows.stream()
                    .mapToInt(row -> rowPenalty(row.cards))
                    .min()
                    .orElse(0);
            return lowestPenalty * (8.0 + profile.patience * 2.0)
                    + card.value * (0.16 + profile.patience * 0.04)
                    + card.bulls * 1.4
                    - profile.riskTolerance * 3.0;
        }
        Row row = state.rows.get(rowIndex);
        int rowSize = row.cards.size();
        int rowPenalty = rowPenalty(row.cards);
        int immediatePenalty = rowSize >= ROW_LIMIT ? rowPenalty : 0;
        int gap = card.value - tailValue(row);
        int projectedSize = rowSize + 1;
        double crowdingRisk = rowSize * (2.3 + profile.patience * 0.8);
        double fifthCardRisk = projectedSize == ROW_LIMIT
                ? (9.0 + rowPenalty * 1.7) * (1.0 + profile.patience * 0.35 - profile.riskTolerance * 0.2)
                : 0.0;
        double fourthCardRisk = projectedSize == ROW_LIMIT - 1
                ? (2.2 + rowPenalty * 0.35) * (1.0 + profile.patience * 0.25)
                : 0.0;
        double gapRisk = Math.max(0, gap - 10) * (0.18 + profile.riskTolerance * 0.08);
        double closeFitBonus = Math.max(0, 12 - gap) * (0.45 + profile.patience * 0.25);
        double highBullUnloadBonus = immediatePenalty == 0 && projectedSize < ROW_LIMIT
                ? card.bulls * (0.28 + profile.disruption * 0.35)
                : 0.0;
        return immediatePenalty * (12.0 + profile.patience * 2.0)
                + crowdingRisk
                + fifthCardRisk
                + fourthCardRisk
                + gapRisk
                - closeFitBonus
                - highBullUnloadBonus;
    }

    private int chooseBotRowIndex(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("SIX_NIMMT", seatNo);
        int bestIndex = 0;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < state.rows.size(); i++) {
            Row row = state.rows.get(i);
            double score = rowPenalty(row.cards) * (1.0 + profile.patience * 0.25)
                    + row.cards.size() * 0.8
                    + profile.noise("six-row", state.turnNo, i) * 0.5;
            if (score < bestScore) {
                bestScore = score;
                bestIndex = i;
            }
        }
        return bestIndex;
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
        public List<Event> events = new ArrayList<>();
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
