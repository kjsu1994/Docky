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

    private final MemberService memberService;
    private final RedisTemplate<String, Object> redisTemplate;
    private final Random random = new Random();

    private final double[] PLINKO_MULTIPLIERS = {30.0, 10.0, 5.0, 1.0, 1.0, 5.0, 10.0, 30.0};
    private final int PLINKO_ROWS = 7; // 7행이어야 슬롯 8개가 나옴
    
    // Redis 키 설정
    private final String REDIS_DICE_KEY = "game:dice:values:";
    private final String REDIS_MARBLE_KEY = "game:marbles:";

    /**
     * 1단계: 주사위 초기 굴리기 (5개 모두)
     */
    public DiceResult rollDice(Long memberId) {
        List<Integer> dice = new ArrayList<>();
        for (int i = 0; i < 5; i++) dice.add(random.nextInt(6) + 1);
        
        // 현재 주사위 눈을 Redis에 임시 저장 (재굴림을 위해)
        redisTemplate.opsForValue().set(REDIS_DICE_KEY + memberId, dice, 5, TimeUnit.MINUTES);

        int marbles = calculateBaseMarbles(dice);
        return DiceResult.builder()
                .dice(dice)
                .rankName(getRankName(marbles))
                .marbles(marbles)
                .canReroll(true) // 재굴림 가능 상태
                .build();
    }

    /**
     * 1.5단계: 선택적 재굴림 (Re-roll)
     * @param keepIndices 유지하고 싶은 주사위의 인덱스 (0~4)
     */
    public DiceResult rerollDice(Long memberId, List<Integer> keepIndices) {
        // 무조건 1개 이상, 최대 4개까지만 선택 가능
        if (keepIndices == null || keepIndices.isEmpty() || keepIndices.size() > 4) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        // 기존 주사위 정보 가져오기
        List<Integer> currentDice = readDiceValues(REDIS_DICE_KEY + memberId);
        if (currentDice == null) throw new RuntimeException("진행 중인 게임이 없습니다.");

        List<Integer> newDice = new ArrayList<>(Collections.nCopies(5, 0));
        
        // 선택한 인덱스 유지 및 나머지는 새로 굴림
        for (int i = 0; i < 5; i++) {
            if (keepIndices.contains(i)) {
                newDice.set(i, currentDice.get(i));
            } else {
                newDice.set(i, random.nextInt(6) + 1);
            }
        }

        // 최종 구슬 개수 계산 및 저장
        int marbles = calculateBaseMarbles(newDice);
        redisTemplate.opsForValue().set(REDIS_MARBLE_KEY + memberId, marbles, 5, TimeUnit.MINUTES);
        
        // 재굴림 후에는 주사위 값 세션 삭제 (재도전은 1회만 가능하도록 설정)
        redisTemplate.delete(REDIS_DICE_KEY + memberId);

        return DiceResult.builder()
                .dice(newDice)
                .rankName(getRankName(marbles))
                .marbles(marbles)
                .canReroll(false) // 재굴림 완료
                .build();
    }

    /**
     * 2단계: 플링코 실행
     */
    @Transactional
    public PlinkoResult playPlinko(Long memberId) {
        // Redis에서 저장된 구슬 개수 가져오기 (안전한 변환)
        Object marbleObj = redisTemplate.opsForValue().get(REDIS_MARBLE_KEY + memberId);
        Integer marbles = null;

        if (marbleObj != null) {
            marbles = Integer.parseInt(marbleObj.toString());
        } else {
            // 재굴림을 안 하고 바로 플링코를 하려는 경우, 초기 롤 주사위 정보 확인
            List<Integer> dice = readDiceValues(REDIS_DICE_KEY + memberId);
            if (dice != null) {
                marbles = calculateBaseMarbles(dice);
            }
        }

        if (marbles == null || marbles <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        Member member = memberService.findVerifiedMember(memberId);
        List<Integer> landingSlots = new ArrayList<>();
        double totalEarnedPoints = 0;

        for (int i = 0; i < marbles; i++) {
            int slot = simulatePlinkoPath();
            landingSlots.add(slot);
            totalEarnedPoints += PLINKO_MULTIPLIERS[slot];
        }

        int finalScore = (int) Math.round(totalEarnedPoints);
        member.setPoint(member.getPoint() + finalScore);

        // 게임 관련 모든 데이터 삭제
        redisTemplate.delete(REDIS_MARBLE_KEY + memberId);
        redisTemplate.delete(REDIS_DICE_KEY + memberId);

        return PlinkoResult.builder()
                .marblesUsed(marbles)
                .landingSlots(landingSlots)
                .multipliers(Arrays.stream(PLINKO_MULTIPLIERS).boxed().collect(Collectors.toList()))
                .earnedPoint(finalScore)
                .totalPoint(member.getPoint())
                .build();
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
        if (distinctDice.size() < 5) return false;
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

    // Redis game state is stored as Object, so validate before converting to dice values.
    // Redis 게임 상태는 Object 로 읽히므로 주사위 목록 사용 전에 타입을 검증한다.
    private List<Integer> readDiceValues(String redisKey) {
        Object stored = redisTemplate.opsForValue().get(redisKey);
        if (!(stored instanceof List<?>)) {
            return null;
        }

        List<?> rawList = (List<?>) stored;
        if (rawList.stream().anyMatch(item -> !(item instanceof Integer))) {
            return null;
        }

        return rawList.stream()
                .map(Integer.class::cast)
                .collect(Collectors.toList());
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
