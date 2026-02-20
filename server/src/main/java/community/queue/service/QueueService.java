package community.queue.service;

import community.queue.dto.QueueResponseDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Set;

/**
 * 가상 대기열 핵심 서비스 로직
 * (Redis ZSet을 활용하여 순번 보장 및 상태 관리)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class QueueService {

    private final RedisTemplate<String, Object> redisTemplate;

    private static final String WAITING_KEY = "queue:waiting"; // 대기열 키
    private static final String ACTIVE_KEY = "queue:active";   // 입장 허용 목록 키
    private static final long AVG_PROCESS_TIME_SEC = 2;       // 인당 평균 처리 예상 시간 (초)

    /**
     * 대기열 진입 (줄서기 시작)
     */
    public QueueResponseDto joinQueue(String userId) {
        // 1. 이미 입장 허용된 유저인지 확인
        if (Boolean.TRUE.equals(redisTemplate.opsForSet().isMember(ACTIVE_KEY, userId))) {
            return QueueResponseDto.builder()
                    .userId(userId)
                    .rank(-1L)
                    .status("ALLOWED")
                    .build();
        }

        // 2. 대기열에 등록 (이미 있으면 점수만 갱신하거나 무시됨 - Redis ZSet 특성)
        long score = System.currentTimeMillis();
        redisTemplate.opsForZSet().add(WAITING_KEY, userId, score);

        log.info("유저 [{}] 대기열 진입 완료", userId);
        return getQueueStatus(userId);
    }

    /**
     * 현재 대기 상태 조회 (내 순서 확인)
     */
    public QueueResponseDto getQueueStatus(String userId) {
        // 1. 입장 허용 여부 우선 확인
        if (Boolean.TRUE.equals(redisTemplate.opsForSet().isMember(ACTIVE_KEY, userId))) {
            return QueueResponseDto.builder()
                    .userId(userId)
                    .rank(-1L)
                    .status("ALLOWED")
                    .build();
        }

        // 2. 대기열 내 순위 조회 (0부터 시작)
        Long rank = redisTemplate.opsForZSet().rank(WAITING_KEY, userId);
        Long total = redisTemplate.opsForZSet().zCard(WAITING_KEY);

        if (rank == null) {
            // 대기열에 없는 경우 새로 가입 처리하거나 에러 반환 (여기서는 새로 가입으로 유도 가능)
            return joinQueue(userId);
        }

        // 3. 예상 대기 시간 계산 (내 앞의 인원 * 평균 처리 시간)
        long expectedTime = rank * AVG_PROCESS_TIME_SEC;

        return QueueResponseDto.builder()
                .userId(userId)
                .rank(rank)
                .totalWaiting(total)
                .expectedTime(expectedTime)
                .status("WAITING")
                .build();
    }

    /**
     * 대기열에서 일정 인원을 퇴장시키고 입장 허용 목록으로 이동 (스케줄러에서 호출)
     */
    public void allowEntry(int count) {
        // 1. 대기열에서 가장 오래된 유저 'count'명 추출
        Set<Object> waitingUsers = redisTemplate.opsForZSet().range(WAITING_KEY, 0, count - 1);

        if (waitingUsers != null && !waitingUsers.isEmpty()) {
            for (Object user : waitingUsers) {
                String userId = (String) user;
                // 2. 입장 허용 목록(Active Set)으로 이동
                redisTemplate.opsForSet().add(ACTIVE_KEY, userId);
                // 3. 대기열(Waiting ZSet)에서 제거
                redisTemplate.opsForZSet().remove(WAITING_KEY, userId);
                log.info("유저 [{}] 입장 허용 완료 (Active 이동)", userId);
            }
        }
    }

    /**
     * 서비스 이용 완료 후 세션 만료 처리 (명시적으로 나가기)
     */
    public void leaveQueue(String userId) {
        redisTemplate.opsForSet().remove(ACTIVE_KEY, userId);
        redisTemplate.opsForZSet().remove(WAITING_KEY, userId);
        log.info("유저 [{}] 시스템 퇴장 완료", userId);
    }
}
