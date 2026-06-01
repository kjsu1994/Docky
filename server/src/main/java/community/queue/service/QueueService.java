package community.queue.service;

import community.queue.dto.QueueResponseDto;
import community.stats.service.AnomalyDetectionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class QueueService {

    private final RedisTemplate<String, Object> redisTemplate;
    private final AnomalyDetectionService anomalyDetectionService;

    private static final String WAITING_KEY = "queue:waiting";
    private static final String ACTIVE_KEY = "queue:active";
    private static final String ACTIVE_EXPIRES_KEY = "queue:active:expires";
    private static final String RESUME_SCORE_PREFIX = "queue:resume:score:";
    private static final String QUEUE_BLOCK_PREFIX = "queue:block:user:";

    private static final long AVG_PROCESS_TIME_SEC = 2;
    private static final long ACTIVE_TTL_SEC = 180;
    private static final long REJOIN_GRACE_SEC = 60;
    private static final long STARVATION_WAIT_SEC = 120;
    private static final long STARVATION_BONUS_MS = 30_000;
    private static final int MAX_ACTIVE_USERS = 200;
    private static final long MIN_POLL_INTERVAL_SEC = 2;
    private static final long MAX_POLL_INTERVAL_SEC = 8;

    public QueueResponseDto joinQueue(String userId) {
        cleanupExpiredActiveUsers();
        detectAndLogAnomaly("queue.join", userId, 30);

        // 운영자가 차단한 사용자는 큐에 진입시키지 않는다.
        if (isQueueBlocked(userId)) {
            return QueueResponseDto.builder()
                    .userId(userId)
                    .rank(-1L)
                    .totalWaiting(redisTemplate.opsForZSet().zCard(WAITING_KEY))
                    .expectedTime(0L)
                    .waitedSeconds(0L)
                    .priority("BLOCKED")
                    .rejoinGraceSeconds(0L)
                    .pollIntervalSeconds(0L)
                    .status("BLOCKED")
                    .build();
        }

        if (Boolean.TRUE.equals(redisTemplate.opsForSet().isMember(ACTIVE_KEY, userId))) {
            return QueueResponseDto.builder()
                    .userId(userId)
                    .rank(-1L)
                    .totalWaiting(redisTemplate.opsForZSet().zCard(WAITING_KEY))
                    .expectedTime(0L)
                    .waitedSeconds(0L)
                    .priority("NORMAL")
                    .rejoinGraceSeconds(resolveGraceSeconds(userId))
                    .pollIntervalSeconds(0L)
                    .status("ALLOWED")
                    .build();
        }

        Double existingScore = redisTemplate.opsForZSet().score(WAITING_KEY, userId);
        if (existingScore != null) {
            saveResumeScore(userId, existingScore.longValue());
            return getQueueStatus(userId);
        }

        long joinScore = resolveJoinScore(userId);
        redisTemplate.opsForZSet().add(WAITING_KEY, userId, joinScore);
        saveResumeScore(userId, joinScore);

        log.info("[QUEUE] user={} joined waiting queue score={}", userId, joinScore);
        return getQueueStatus(userId);
    }

    public QueueResponseDto getQueueStatus(String userId) {
        cleanupExpiredActiveUsers();
        detectAndLogAnomaly("queue.status", userId, 120);

        if (isQueueBlocked(userId)) {
            return QueueResponseDto.builder()
                    .userId(userId)
                    .rank(-1L)
                    .totalWaiting(redisTemplate.opsForZSet().zCard(WAITING_KEY))
                    .expectedTime(0L)
                    .waitedSeconds(0L)
                    .priority("BLOCKED")
                    .rejoinGraceSeconds(0L)
                    .pollIntervalSeconds(0L)
                    .status("BLOCKED")
                    .build();
        }

        if (Boolean.TRUE.equals(redisTemplate.opsForSet().isMember(ACTIVE_KEY, userId))) {
            return QueueResponseDto.builder()
                    .userId(userId)
                    .rank(-1L)
                    .totalWaiting(redisTemplate.opsForZSet().zCard(WAITING_KEY))
                    .expectedTime(0L)
                    .waitedSeconds(0L)
                    .priority("NORMAL")
                    .rejoinGraceSeconds(resolveGraceSeconds(userId))
                    .pollIntervalSeconds(0L)
                    .status("ALLOWED")
                    .build();
        }

        Long zeroBasedRank = redisTemplate.opsForZSet().rank(WAITING_KEY, userId);
        Long total = redisTemplate.opsForZSet().zCard(WAITING_KEY);

        if (zeroBasedRank == null) {
            return joinQueue(userId);
        }

        long displayRank = zeroBasedRank + 1;
        long waitedSeconds = resolveWaitedSeconds(userId);
        long expectedTime = zeroBasedRank * AVG_PROCESS_TIME_SEC;
        String priority = waitedSeconds >= STARVATION_WAIT_SEC ? "STARVING" : "NORMAL";

        return QueueResponseDto.builder()
                .userId(userId)
                .rank(displayRank)
                .totalWaiting(total)
                .expectedTime(expectedTime)
                .waitedSeconds(waitedSeconds)
                .priority(priority)
                .rejoinGraceSeconds(resolveGraceSeconds(userId))
                .pollIntervalSeconds(resolvePollIntervalSeconds(displayRank, total))
                .status("WAITING")
                .build();
    }

    public void allowEntry(int count) {
        cleanupExpiredActiveUsers();

        Long activeCount = redisTemplate.opsForSet().size(ACTIVE_KEY);
        long currentActive = activeCount == null ? 0L : activeCount;
        long availableSlots = Math.max(0, MAX_ACTIVE_USERS - currentActive);
        if (availableSlots == 0) {
            return;
        }

        int permitCount = (int) Math.min(count, availableSlots);
        int candidateWindow = Math.max(permitCount * 3, permitCount);

        Set<Object> candidates = redisTemplate.opsForZSet().range(WAITING_KEY, 0, candidateWindow - 1);
        if (candidates == null || candidates.isEmpty()) {
            return;
        }

        long now = System.currentTimeMillis();
        List<String> selected = new ArrayList<>(candidates.stream()
                .map(String.class::cast)
                .filter(Objects::nonNull)
                .filter(userId -> !isQueueBlocked(userId))
                .sorted(Comparator.comparingDouble(userId -> effectiveQueueScore(userId, now)))
                .limit(permitCount)
                .collect(Collectors.toList()));

        for (String userId : selected) {
            redisTemplate.opsForSet().add(ACTIVE_KEY, userId);
            redisTemplate.opsForZSet().remove(WAITING_KEY, userId);
            redisTemplate.opsForZSet().add(ACTIVE_EXPIRES_KEY, userId, now + (ACTIVE_TTL_SEC * 1000.0));
            redisTemplate.delete(RESUME_SCORE_PREFIX + userId);
            log.info("[QUEUE] user={} allowed entry", userId);
        }
    }

    public void leaveQueue(String userId) {
        redisTemplate.opsForSet().remove(ACTIVE_KEY, userId);
        redisTemplate.opsForZSet().remove(WAITING_KEY, userId);
        redisTemplate.opsForZSet().remove(ACTIVE_EXPIRES_KEY, userId);
        redisTemplate.delete(RESUME_SCORE_PREFIX + userId);
        log.info("[QUEUE] user={} left queue", userId);
    }

    private void cleanupExpiredActiveUsers() {
        long now = System.currentTimeMillis();
        Set<Object> expired = redisTemplate.opsForZSet().rangeByScore(ACTIVE_EXPIRES_KEY, 0, now);
        if (expired == null || expired.isEmpty()) {
            return;
        }

        for (Object value : expired) {
            String userId = String.valueOf(value);
            redisTemplate.opsForSet().remove(ACTIVE_KEY, userId);
            redisTemplate.opsForZSet().remove(ACTIVE_EXPIRES_KEY, userId);
            log.info("[QUEUE] user={} active session expired", userId);
        }
    }

    private long resolveJoinScore(String userId) {
        Object resumeValue = redisTemplate.opsForValue().get(RESUME_SCORE_PREFIX + userId);
        if (resumeValue instanceof Number) {
            long restored = ((Number) resumeValue).longValue();
            log.info("[QUEUE] user={} restored queue score={}", userId, restored);
            return restored;
        }
        if (resumeValue instanceof String) {
            try {
                long restored = Long.parseLong((String) resumeValue);
                log.info("[QUEUE] user={} restored queue score={}", userId, restored);
                return restored;
            } catch (NumberFormatException ignored) {
            }
        }
        return System.currentTimeMillis();
    }

    private void saveResumeScore(String userId, long score) {
        redisTemplate.opsForValue().set(RESUME_SCORE_PREFIX + userId, score, REJOIN_GRACE_SEC, TimeUnit.SECONDS);
    }

    private long resolveGraceSeconds(String userId) {
        Long ttl = redisTemplate.getExpire(RESUME_SCORE_PREFIX + userId, TimeUnit.SECONDS);
        return ttl == null || ttl < 0 ? 0L : ttl;
    }

    private long resolvePollIntervalSeconds(long rank, Long totalWaiting) {
        long total = totalWaiting == null ? 0L : totalWaiting;
        if (rank <= 5) {
            return MIN_POLL_INTERVAL_SEC;
        }
        if (total >= 100) {
            return MAX_POLL_INTERVAL_SEC;
        }
        if (total >= 50) {
            return 5L;
        }
        return 3L;
    }

    private long resolveWaitedSeconds(String userId) {
        Double score = redisTemplate.opsForZSet().score(WAITING_KEY, userId);
        if (score == null) {
            return 0L;
        }
        long waitedMillis = Math.max(0L, System.currentTimeMillis() - score.longValue());
        return waitedMillis / 1000L;
    }

    private double effectiveQueueScore(String userId, long nowMillis) {
        Double rawScore = redisTemplate.opsForZSet().score(WAITING_KEY, userId);
        if (rawScore == null) {
            return Double.MAX_VALUE;
        }

        double effective = rawScore;
        long waitedMillis = Math.max(0L, nowMillis - rawScore.longValue());
        if (waitedMillis >= STARVATION_WAIT_SEC * 1000L) {
            effective -= STARVATION_BONUS_MS;
        }
        return effective;
    }

    private void detectAndLogAnomaly(String metric, String userId, long hardLimitPerMinute) {
        AnomalyDetectionService.DetectionResult result =
                anomalyDetectionService.evaluate(metric, userId, hardLimitPerMinute);
        if (result.isSuspicious()) {
            log.warn("[QUEUE-ANOMALY] metric={}, user={}, count={}, zScore={}, limitExceeded={}, zScoreExceeded={}",
                    result.getMetric(),
                    result.getActorId(),
                    result.getCount(),
                    result.getZScore(),
                    result.isLimitExceeded(),
                    result.isZScoreExceeded());
        }
    }

    private boolean isQueueBlocked(String userId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(QUEUE_BLOCK_PREFIX + userId));
    }
}
