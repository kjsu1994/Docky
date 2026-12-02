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
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;

@Component
public class MaheRules {
    private static final int TRACK_SIZE = 21;
    private static final int MAX_DICE = 3;
    private static final int MAX_SAFE_SUM = 7;
    private static final int FINAL_EGG_VALUE = 7;

    private final IntSupplier dieSupplier;

    public MaheRules() {
        this(() -> ThreadLocalRandom.current().nextInt(1, 7));
    }

    MaheRules(IntSupplier dieSupplier) {
        this.dieSupplier = dieSupplier;
    }

    public State newGame(int playerCount) {
        return newGame(TabletopGameVariant.MAHE_BASE, playerCount);
    }

    public State newGame(TabletopGameVariant variant, int playerCount) {
        TabletopGameVariant effectiveVariant = variant == null ? TabletopGameVariant.MAHE_BASE : variant;
        if (effectiveVariant.getGameCode() != TabletopGameCode.MAHE
                || playerCount < effectiveVariant.getMinPlayers()
                || playerCount > effectiveVariant.getMaxPlayers()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        State state = new State();
        state.game = "MAHE";
        state.variantCode = effectiveVariant.getCode();
        state.variantName = effectiveVariant.getDisplayName();
        state.trackSize = TRACK_SIZE;
        state.playerCount = playerCount;
        state.phase = "ROLLING";
        state.activeSeatNo = 1;
        state.decisionSeatNo = 1;
        state.eggDeck = shuffledEggDeck();
        state.currentEgg = drawEgg(state);
        for (int seatNo = 1; seatNo <= playerCount; seatNo++) {
            Turtle turtle = new Turtle();
            turtle.seatNo = seatNo;
            turtle.position = 0;
            state.turtles.add(turtle);

            ScoreSummary score = new ScoreSummary();
            score.seatNo = seatNo;
            score.label = "플레이어 " + seatNo;
            state.scores.add(score);
        }
        beginTurn(state, 1);
        return state;
    }

    public State newGame(TabletopGameVariant variant, int playerCount, List<Integer> botSeatNos) {
        State state = newGame(variant, playerCount);
        state.botSeatNos = sanitizedBotSeatNos(playerCount, botSeatNos);
        state.botProfiles = TabletopBotProfile.snapshotsFor("MAHE", state.botSeatNos);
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
        if ("CHOOSE_DICE_COUNT".equals(actionType)) {
            chooseDiceCount(state, seatNo, request == null ? null : request.getDiceCount());
            playBots(state);
            return state;
        }
        if (seatNo != state.activeSeatNo || !"ROLLING".equals(state.phase)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        if ("ROLL_DIE".equals(actionType)) {
            rollDie(state);
            playBots(state);
            return state;
        }
        if ("STOP_ROLLING".equals(actionType)) {
            stopRolling(state);
            playBots(state);
            return state;
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    public void playBots(State state) {
        if (state == null || state.botSeatNos == null || state.botSeatNos.isEmpty()) {
            return;
        }
        int guard = 0;
        while (!"FINISHED".equals(state.phase) && guard++ < 500) {
            if ("CHOOSE_DICE_COUNT".equals(state.phase)) {
                if (!isBot(state, state.decisionSeatNo)) {
                    return;
                }
                chooseDiceCount(state, state.decisionSeatNo, chooseBotDiceCount(state, state.decisionSeatNo));
                continue;
            }
            if (!"ROLLING".equals(state.phase) || !isBot(state, state.activeSeatNo)) {
                return;
            }
            if (state.dice.isEmpty() || shouldBotRollAgain(state, state.activeSeatNo)) {
                rollDie(state);
            } else {
                stopRolling(state);
            }
        }
    }

    private boolean isBot(State state, int seatNo) {
        return state.botSeatNos != null && state.botSeatNos.contains(seatNo);
    }

    private int chooseBotDiceCount(State state, int seatNo) {
        TabletopBotProfile profile = TabletopBotProfile.forSeat("MAHE", seatNo);
        int position = turtle(state, state.activeSeatNo).position;
        int distance = TRACK_SIZE - position;
        boolean highReward = state.currentEgg != null && state.currentEgg >= 5;
        double urge = profile.riskTolerance
                + (highReward ? 0.18 : 0.0)
                + (distance <= 8 ? 0.12 : 0.0)
                + profile.noise("mahe-choose", state.moveHistory.size(), state.currentEgg == null ? 0 : state.currentEgg) * 0.18;
        if (distance <= 4 && urge < 0.92) {
            return 1;
        }
        if (urge > 0.86) {
            return 3;
        }
        if (urge > 0.54) {
            return 2;
        }
        return 1;
    }

    private boolean shouldBotRollAgain(State state, int seatNo) {
        if (state.dice.size() >= MAX_DICE || state.diceSum > MAX_SAFE_SUM) {
            return false;
        }
        TabletopBotProfile profile = TabletopBotProfile.forSeat("MAHE", seatNo);
        int position = turtle(state, seatNo).position;
        int projectedSteps = state.diceSum * state.dice.size();
        if (position + projectedSteps >= TRACK_SIZE) {
            return false;
        }
        int distance = TRACK_SIZE - position;
        boolean highReward = state.currentEgg != null && state.currentEgg >= 5;
        double threshold = 0.42
                + profile.riskTolerance * 0.26
                + profile.opportunism * 0.12
                + (highReward ? 0.12 : 0.0)
                + (distance <= 8 ? 0.08 : 0.0);
        double danger = state.diceSum / (double) MAX_SAFE_SUM + (state.dice.size() - 1) * 0.16;
        double jitter = profile.noise("mahe-roll", state.moveHistory.size(), state.diceSum) * 0.16;
        return danger < threshold + jitter;
    }

    private void chooseDiceCount(State state, int seatNo, Integer diceCount) {
        if (!"CHOOSE_DICE_COUNT".equals(state.phase) || seatNo != state.decisionSeatNo) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        int count = sanitizeDiceCount(diceCount);
        state.forcedDiceCount = count;
        state.dice.clear();
        for (int i = 0; i < count; i++) {
            state.dice.add(roll());
        }
        state.diceSum = state.dice.stream().mapToInt(Integer::intValue).sum();
        addHistory(state, "CHOOSE_DICE_COUNT", state.activeSeatNo, state.decisionSeatNo, count, 0, false, 0);
        if (state.diceSum > MAX_SAFE_SUM) {
            bust(state, count);
        } else {
            moveActiveStack(state, state.diceSum * count, count);
        }
    }

    private void rollDie(State state) {
        if (state.dice.size() >= MAX_DICE) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int die = roll();
        state.dice.add(die);
        state.diceSum += die;
        addHistory(state, "ROLL_DIE", state.activeSeatNo, state.activeSeatNo, state.dice.size(), die, false, 0);
        if (state.diceSum > MAX_SAFE_SUM) {
            bust(state, state.dice.size());
            return;
        }
        if (state.dice.size() == MAX_DICE) {
            moveActiveStack(state, state.diceSum * MAX_DICE, MAX_DICE);
        }
    }

    private void stopRolling(State state) {
        if (state.dice.isEmpty() || state.diceSum > MAX_SAFE_SUM) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        int diceCount = state.dice.size();
        moveActiveStack(state, state.diceSum * diceCount, diceCount);
    }

    private void bust(State state, int diceCount) {
        int start = turtle(state, state.activeSeatNo).position;
        List<Integer> movingSeats = removeMovingSegment(state, state.activeSeatNo);
        for (Integer seatNo : movingSeats) {
            turtle(state, seatNo).position = 0;
        }
        addHistory(state, "BUST", state.activeSeatNo, topSeat(movingSeats), diceCount, 0, true, 0, start, 0, movingSeats);
        beginTurn(state, nextSeat(state.activeSeatNo, state.playerCount));
    }

    private void moveActiveStack(State state, int steps, int diceCount) {
        List<Integer> movingSeats = removeMovingSegment(state, state.activeSeatNo);
        Turtle active = turtle(state, state.activeSeatNo);
        int start = active.position;
        int rawDestination = start + steps;
        boolean scored = rawDestination >= TRACK_SIZE;
        int destination = rawDestination % TRACK_SIZE;
        int scorerSeatNo = topSeat(movingSeats);
        int eggValue = 0;
        if (scored && state.currentEgg != null) {
            eggValue = state.currentEgg;
            ScoreSummary scorer = score(state, scorerSeatNo);
            scorer.cards.add(eggValue);
            scorer.score += eggValue;
            advanceEggCard(state);
        }
        for (Integer seatNo : movingSeats) {
            turtle(state, seatNo).position = destination;
        }
        if (destination > 0) {
            PositionStack destinationStack = stackAt(state, destination).orElseGet(() -> {
                PositionStack stack = new PositionStack();
                stack.position = destination;
                state.stacks.add(stack);
                return stack;
            });
            destinationStack.seatNos.addAll(movingSeats);
            sortStacks(state);
        }
        addHistory(state, "MOVE", state.activeSeatNo, scorerSeatNo, diceCount, 0, false, steps, start, destination, movingSeats);
        if (scored) {
            addHistory(state, "SCORE", state.activeSeatNo, scorerSeatNo, diceCount, eggValue, false, steps, start, destination, movingSeats);
        }
        if (state.currentEgg == null) {
            finish(state);
            return;
        }
        beginTurn(state, nextSeat(state.activeSeatNo, state.playerCount));
    }

    private List<Integer> removeMovingSegment(State state, int activeSeatNo) {
        Turtle active = turtle(state, activeSeatNo);
        if (active.position == 0) {
            return new ArrayList<>(List.of(activeSeatNo));
        }
        PositionStack stack = stackAt(state, active.position)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
        int activeIndex = stack.seatNos.indexOf(activeSeatNo);
        if (activeIndex < 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        List<Integer> movingSeats = new ArrayList<>(stack.seatNos.subList(activeIndex, stack.seatNos.size()));
        stack.seatNos.subList(activeIndex, stack.seatNos.size()).clear();
        if (stack.seatNos.isEmpty()) {
            state.stacks.remove(stack);
        }
        return movingSeats;
    }

    private void beginTurn(State state, int seatNo) {
        if ("FINISHED".equals(state.phase)) {
            return;
        }
        state.activeSeatNo = seatNo;
        state.dice.clear();
        state.diceSum = 0;
        state.forcedDiceCount = null;
        Optional<PositionStack> stack = stackContaining(state, seatNo);
        if (stack.isPresent() && topSeat(stack.get().seatNos) != seatNo) {
            state.phase = "CHOOSE_DICE_COUNT";
            state.decisionSeatNo = topSeat(stack.get().seatNos);
        } else {
            state.phase = "ROLLING";
            state.decisionSeatNo = seatNo;
        }
    }

    private Integer drawEgg(State state) {
        if (state.eggDeck == null || state.eggDeck.isEmpty()) {
            return null;
        }
        return state.eggDeck.remove(0);
    }

    private void advanceEggCard(State state) {
        if (state.finalEggRound) {
            state.currentEgg = null;
            return;
        }
        state.currentEgg = drawEgg(state);
        if (state.currentEgg == null) {
            state.currentEgg = FINAL_EGG_VALUE;
            state.finalEggRound = true;
        }
    }

    private List<Integer> shuffledEggDeck() {
        List<Integer> deck = new ArrayList<>();
        for (int value = 1; value <= 6; value++) {
            for (int copy = 0; copy < 4; copy++) {
                deck.add(value);
            }
        }
        Collections.shuffle(deck);
        for (int i = 0; i < 4; i++) {
            deck.remove(0);
        }
        return deck;
    }

    private void finish(State state) {
        state.phase = "FINISHED";
        state.activeSeatNo = 0;
        state.decisionSeatNo = 0;
        int best = state.scores.stream().mapToInt(score -> score.score).max().orElse(0);
        int bestCardCount = state.scores.stream()
                .filter(score -> score.score == best)
                .mapToInt(score -> score.cards.size())
                .max()
                .orElse(0);
        state.scores.forEach(score -> score.winner = score.score == best && score.cards.size() == bestCardCount);
    }

    private int sanitizeDiceCount(Integer diceCount) {
        int count = diceCount == null ? 0 : diceCount;
        if (count < 1 || count > MAX_DICE) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return count;
    }

    private int roll() {
        int value = dieSupplier.getAsInt();
        if (value < 1 || value > 6) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return value;
    }

    private int nextSeat(int seatNo, int playerCount) {
        return seatNo % playerCount + 1;
    }

    private Turtle turtle(State state, int seatNo) {
        return state.turtles.stream()
                .filter(turtle -> turtle.seatNo == seatNo)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private ScoreSummary score(State state, int seatNo) {
        return state.scores.stream()
                .filter(score -> score.seatNo == seatNo)
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE));
    }

    private Optional<PositionStack> stackAt(State state, int position) {
        return state.stacks.stream().filter(stack -> stack.position == position).findFirst();
    }

    private Optional<PositionStack> stackContaining(State state, int seatNo) {
        return state.stacks.stream().filter(stack -> stack.seatNos.contains(seatNo)).findFirst();
    }

    private int topSeat(List<Integer> seatNos) {
        return seatNos.get(seatNos.size() - 1);
    }

    private void sortStacks(State state) {
        state.stacks = state.stacks.stream()
                .sorted(Comparator.comparingInt(stack -> stack.position))
                .collect(Collectors.toList());
    }

    private void addHistory(State state,
                            String actionType,
                            int activeSeatNo,
                            int actorSeatNo,
                            int diceCount,
                            int value,
                            boolean bust,
                            int steps) {
        addHistory(state, actionType, activeSeatNo, actorSeatNo, diceCount, value, bust, steps, null, null, null);
    }

    private void addHistory(State state,
                            String actionType,
                            int activeSeatNo,
                            int actorSeatNo,
                            int diceCount,
                            int value,
                            boolean bust,
                            int steps,
                            Integer fromPosition,
                            Integer toPosition,
                            List<Integer> movingSeatNos) {
        MoveRecord record = new MoveRecord();
        record.turnNumber = state.moveHistory.size() + 1;
        record.actionType = actionType;
        record.activeSeatNo = activeSeatNo;
        record.actorSeatNo = actorSeatNo;
        record.diceCount = diceCount;
        record.value = value;
        record.bust = bust;
        record.steps = steps;
        record.fromPosition = fromPosition;
        record.toPosition = toPosition;
        if (movingSeatNos != null && !movingSeatNos.isEmpty()) {
            record.movingSeatNos = new ArrayList<>(movingSeatNos);
        }
        record.dice = new ArrayList<>(state.dice);
        state.moveHistory.add(record);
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

    public static class State {
        public String game;
        public String variantCode;
        public String variantName;
        public int trackSize;
        public int playerCount;
        public String phase;
        public int activeSeatNo;
        public int decisionSeatNo;
        public Integer currentEgg;
        public boolean finalEggRound;
        public List<Integer> eggDeck = new ArrayList<>();
        public List<Integer> dice = new ArrayList<>();
        public int diceSum;
        public Integer forcedDiceCount;
        public List<Integer> botSeatNos = new ArrayList<>();
        public List<TabletopBotProfile.Snapshot> botProfiles = new ArrayList<>();
        public List<Turtle> turtles = new ArrayList<>();
        public List<PositionStack> stacks = new ArrayList<>();
        public List<ScoreSummary> scores = new ArrayList<>();
        public List<MoveRecord> moveHistory = new ArrayList<>();
    }

    public static class Turtle {
        public int seatNo;
        public int position;
    }

    public static class PositionStack {
        public int position;
        public List<Integer> seatNos = new ArrayList<>();
    }

    public static class ScoreSummary {
        public int seatNo;
        public String label;
        public int score;
        public List<Integer> cards = new ArrayList<>();
        public boolean winner;
    }

    public static class MoveRecord {
        public int turnNumber;
        public String actionType;
        public int activeSeatNo;
        public int actorSeatNo;
        public int diceCount;
        public int value;
        public boolean bust;
        public int steps;
        public Integer fromPosition;
        public Integer toPosition;
        public List<Integer> movingSeatNos = new ArrayList<>();
        public List<Integer> dice = new ArrayList<>();
    }
}
