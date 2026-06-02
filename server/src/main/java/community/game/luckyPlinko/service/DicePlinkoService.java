package community.game.luckyPlinko.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.MemberService;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DicePlinkoService {

    private static final int DICE_COUNT = 5;
    private static final int DIE_MIN_VALUE = 1;
    private static final int DIE_MAX_VALUE = 6;
    private static final int MAX_KEEP_INDICES = DICE_COUNT - 1;
    private static final int MAX_MARBLES = 50;
    private static final int ENTRY_POINT_COST = 100;
    private static final long GAME_STATE_TTL_MINUTES = 5L;
    private static final long GAME_LOCK_TTL_SECONDS = 10L;
    private static final String GAME_ACTION_IN_PROGRESS_MESSAGE = "이전 게임 요청을 처리하는 중입니다. 잠시 후 다시 시도해주세요.";

    private final MemberService memberService;
    private final RedisTemplate<String, Object> redisTemplate;
    private final Random random = new Random();

    private final double[] PLINKO_MULTIPLIERS = {30.0, 10.0, 5.0, 1.0, 1.0, 5.0, 10.0, 30.0};
    private final int PLINKO_ROWS = 7; // 7행이어야 슬롯 8개가 나옴
    
    // Redis 키 설정
    private final String REDIS_DICE_KEY = "game:dice:values:";
    private final String REDIS_MARBLE_KEY = "game:marbles:";
    private final String REDIS_LOCK_KEY = "game:lock:";

    /**
     * 1단계: 주사위 초기 굴리기 (5개 모두)
     */
    @Transactional
    public DiceResult rollDice(Long memberId) {
        Member member = memberService.findVerifiedMemberForUpdate(memberId);
        if (member.getPoint() < ENTRY_POINT_COST) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "플링코를 시작하려면 100포인트가 필요합니다.");
        }
        if (!tryAcquireGameLock(memberId)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, GAME_ACTION_IN_PROGRESS_MESSAGE);
        }
        try {
            member.setPoint(member.getPoint() - ENTRY_POINT_COST);

            List<Integer> dice = new ArrayList<>();
            for (int i = 0; i < DICE_COUNT; i++) dice.add(rollDie());

            redisTemplate.delete(REDIS_MARBLE_KEY + memberId);

            // 현재 주사위 눈을 Redis에 임시 저장 (재굴림을 위해)
            redisTemplate.opsForValue().set(REDIS_DICE_KEY + memberId, dice, GAME_STATE_TTL_MINUTES, TimeUnit.MINUTES);

            int marbles = calculateBaseMarbles(dice);
            return DiceResult.builder()
                    .dice(dice)
                    .rankName(getRankName(marbles))
                    .marbles(marbles)
                    .canReroll(true) // 재굴림 가능 상태
                    .totalPoint(member.getPoint())
                    .build();
        } finally {
            releaseGameLock(memberId);
        }
    }

    /**
     * 1.5단계: 선택적 재굴림 (Re-roll)
     * @param keepIndices 유지하고 싶은 주사위의 인덱스 (0~4)
     */
    public DiceResult rerollDice(Long memberId, List<Integer> keepIndices) {
        Set<Integer> keepIndexSet = validateKeepIndices(keepIndices);
        if (!tryAcquireGameLock(memberId)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, GAME_ACTION_IN_PROGRESS_MESSAGE);
        }
        try {
            // 기존 주사위 정보 가져오기
            List<Integer> currentDice = readDiceValues(REDIS_DICE_KEY + memberId);
            if (currentDice == null) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "진행 중인 플링코 게임이 없습니다. 주사위를 먼저 굴려주세요.");
            }

            List<Integer> newDice = new ArrayList<>(Collections.nCopies(DICE_COUNT, 0));

            // 선택한 인덱스 유지 및 나머지는 새로 굴림
            for (int i = 0; i < DICE_COUNT; i++) {
                if (keepIndexSet.contains(i)) {
                    newDice.set(i, currentDice.get(i));
                } else {
                    newDice.set(i, rollDie());
                }
            }

            // 최종 구슬 개수 계산 및 저장
            int marbles = calculateBaseMarbles(newDice);
            redisTemplate.opsForValue().set(REDIS_MARBLE_KEY + memberId, marbles, GAME_STATE_TTL_MINUTES, TimeUnit.MINUTES);

            // 재굴림 후에는 주사위 값 세션 삭제 (재도전은 1회만 가능하도록 설정)
            redisTemplate.delete(REDIS_DICE_KEY + memberId);

            return DiceResult.builder()
                    .dice(newDice)
                    .rankName(getRankName(marbles))
                    .marbles(marbles)
                    .canReroll(false) // 재굴림 완료
                    .build();
        } finally {
            releaseGameLock(memberId);
        }
    }

    /**
     * 2단계: 플링코 실행
     */
    @Transactional
    public PlinkoResult playPlinko(Long memberId) {
        if (!tryAcquireGameLock(memberId)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, GAME_ACTION_IN_PROGRESS_MESSAGE);
        }
        try {
            Integer marbles = readMarbleCount(REDIS_MARBLE_KEY + memberId);

            if (marbles == null) {
                List<Integer> dice = readDiceValues(REDIS_DICE_KEY + memberId);
                if (dice != null) {
                    marbles = calculateBaseMarbles(dice);
                }
            }

            if (marbles == null || marbles <= 0) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }

            Member member = memberService.findVerifiedMemberForUpdate(memberId);
            List<Integer> landingSlots = new ArrayList<>();
            double totalEarnedPoints = 0;

            for (int i = 0; i < marbles; i++) {
                int slot = simulatePlinkoPath();
                landingSlots.add(slot);
                totalEarnedPoints += PLINKO_MULTIPLIERS[slot];
            }

            int finalScore = (int) Math.round(totalEarnedPoints);
            member.setPoint(member.getPoint() + finalScore);

            redisTemplate.delete(REDIS_MARBLE_KEY + memberId);
            redisTemplate.delete(REDIS_DICE_KEY + memberId);

            return PlinkoResult.builder()
                    .marblesUsed(marbles)
                    .landingSlots(landingSlots)
                    .multipliers(Arrays.stream(PLINKO_MULTIPLIERS).boxed().collect(Collectors.toList()))
                    .earnedPoint(finalScore)
                    .totalPoint(member.getPoint())
                    .build();
        } finally {
            releaseGameLock(memberId);
        }
    }

    private int rollDie() {
        return random.nextInt(DIE_MAX_VALUE - DIE_MIN_VALUE + 1) + DIE_MIN_VALUE;
    }

    private Set<Integer> validateKeepIndices(List<Integer> keepIndices) {
        // 재굴림은 1회만 허용되므로 유지 인덱스는 중복 없이 1~4개, 0~4 범위여야 한다.
        if (keepIndices == null || keepIndices.isEmpty() || keepIndices.size() > MAX_KEEP_INDICES) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        Set<Integer> uniqueIndices = new LinkedHashSet<>();
        for (Integer index : keepIndices) {
            if (index == null || index < 0 || index >= DICE_COUNT || !uniqueIndices.add(index)) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
        }
        return uniqueIndices;
    }

    private int calculateBaseMarbles(List<Integer> dice) {
        // 정렬해서 판정 (스트레이트 확인용)
        List<Integer> sortedDice = new ArrayList<>(dice);
        Collections.sort(sortedDice);

        Map<Integer, Integer> counts = new HashMap<>();
        for (int d : dice) counts.put(d, counts.getOrDefault(d, 0) + 1);

        List<Integer> sortedCounts = counts.values().stream()
                .sorted(Comparator.reverseOrder())
                .collect(Collectors.toList());

        if (sortedCounts.get(0) == 5) return 50;
        if (isStraight(sortedDice)) return 25;
        if (sortedCounts.get(0) == 4) return 15;
        if (sortedCounts.get(0) == 3 && sortedCounts.size() > 1 && sortedCounts.get(1) == 2) return 8;
        if (sortedCounts.get(0) == 3) return 3;
        if (sortedCounts.get(0) == 2 && sortedCounts.size() > 1 && sortedCounts.get(1) == 2) return 2;
        if (sortedCounts.get(0) == 2) return 1;
        return 0;
    }

    private boolean isStraight(List<Integer> sortedDice) {
        List<Integer> distinctDice = sortedDice.stream().distinct().collect(Collectors.toList());
        if (distinctDice.size() < DICE_COUNT) return false;
        for (int i = 0; i < distinctDice.size() - 1; i++) {
            if (distinctDice.get(i + 1) != distinctDice.get(i) + 1) return false;
        }
        return true;
    }

    private int simulatePlinkoPath() {
        int position = 0;
        for (int i = 0; i < PLINKO_ROWS; i++) {
            if (random.nextBoolean()) position++;
        }
        return position;
    }

    private Integer readMarbleCount(String redisKey) {
        Object stored = redisTemplate.opsForValue().get(redisKey);
        if (stored == null) {
            return null;
        }

        try {
            int marbles = Integer.parseInt(stored.toString());
            if (marbles < 1 || marbles > MAX_MARBLES) {
                return null;
            }
            return marbles;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private boolean tryAcquireGameLock(Long memberId) {
        return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(
                REDIS_LOCK_KEY + memberId,
                "LOCKED",
                GAME_LOCK_TTL_SECONDS,
                TimeUnit.SECONDS
        ));
    }

    private void releaseGameLock(Long memberId) {
        redisTemplate.delete(REDIS_LOCK_KEY + memberId);
    }

    // Redis game state is stored as Object, so validate before converting to dice values.
    // Redis 게임 상태는 Object 로 읽히므로 주사위 목록 사용 전에 타입을 검증한다.
    private List<Integer> readDiceValues(String redisKey) {
        Object stored = redisTemplate.opsForValue().get(redisKey);
        if (!(stored instanceof List<?>)) {
            return null;
        }

        List<?> rawList = (List<?>) stored;
        if (rawList.size() != DICE_COUNT) {
            return null;
        }

        List<Integer> dice = new ArrayList<>();
        for (Object item : rawList) {
            if (!(item instanceof Integer)) {
                return null;
            }

            int value = (Integer) item;
            if (value < DIE_MIN_VALUE || value > DIE_MAX_VALUE) {
                return null;
            }
            dice.add(value);
        }

        return dice;
    }

    private String getRankName(int score) {
        switch (score) {
            case 50: return "LUCKY (YACHT)";
            case 25: return "STRAIGHT";
            case 15: return "FOUR CARD";
            case 8: return "FULL HOUSE";
            case 3: return "TRIPLE";
            case 2: return "TWO PAIR";
            case 1: return "ONE PAIR";
            default: return "NONE";
        }
    }

    @Getter @Builder @AllArgsConstructor @NoArgsConstructor
    public static class DiceResult {
        private List<Integer> dice;
        private String rankName;
        private int marbles;
        private boolean canReroll;
        private Integer totalPoint;
    }

    @Getter @Builder @AllArgsConstructor @NoArgsConstructor
    public static class PlinkoResult {
        private int marblesUsed;
        private List<Integer> landingSlots;
        private List<Double> multipliers;
        private int earnedPoint;
        private int totalPoint;
    }
}
