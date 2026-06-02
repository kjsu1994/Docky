package community.queue.service;

import community.queue.dto.QueueResponseDto;
import community.stats.service.AnomalyDetectionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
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
    private static final long ACTIVE_CLEANUP_BATCH_SIZE = 200L;
    private static final long MIN_POLL_INTERVAL_SEC = 2;
    private static final long MAX_POLL_INTERVAL_SEC = 8;

    public QueueResponseDto joinQueue(String userId) {
        cleanupExpiredActiveUsers();
        detectAndLogAnomaly("queue.join", userId, 30);

        // 운영자가 차단한 사용자는 큐에 진입시키지 않는다.
        if (isQueueBlocked(userId)) {
            evictBlockedUser(userId);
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

        log.info("[QUEUE] joined waiting queue. actorType={}, actorHash={}", queueActorType(userId), queueActorHash(userId));
        return getQueueStatus(userId);
    }

    public QueueResponseDto getQueueStatus(String userId) {
        cleanupExpiredActiveUsers();
        detectAndLogAnomaly("queue.status", userId, 120);
        QueueStatusSnapshot snapshot = readQueueStatusSnapshot(userId);

        if (snapshot.queueBlocked) {
            evictBlockedUser(userId);
            return QueueResponseDto.builder()
                    .userId(userId)
                    .rank(-1L)
                    .totalWaiting(snapshot.totalWaiting)
                    .expectedTime(0L)
                    .waitedSeconds(0L)
                    .priority("BLOCKED")
                    .rejoinGraceSeconds(0L)
                    .pollIntervalSeconds(0L)
                    .status("BLOCKED")
                    .build();
        }

        if (snapshot.active) {
            return QueueResponseDto.builder()
                    .userId(userId)
                    .rank(-1L)
                    .totalWaiting(snapshot.totalWaiting)
                    .expectedTime(0L)
                    .waitedSeconds(0L)
                    .priority("NORMAL")
                    .rejoinGraceSeconds(snapshot.rejoinGraceSeconds)
                    .pollIntervalSeconds(0L)
                    .status("ALLOWED")
                    .build();
        }

        if (snapshot.zeroBasedRank == null) {
            return joinQueue(userId);
        }

        long displayRank = snapshot.zeroBasedRank + 1;
        long waitedSeconds = resolveWaitedSeconds(snapshot.waitingScore);
        long expectedTime = snapshot.zeroBasedRank * AVG_PROCESS_TIME_SEC;
        String priority = waitedSeconds >= STARVATION_WAIT_SEC ? "STARVING" : "NORMAL";

        return QueueResponseDto.builder()
                .userId(userId)
                .rank(displayRank)
                .totalWaiting(snapshot.totalWaiting)
                .expectedTime(expectedTime)
                .waitedSeconds(waitedSeconds)
                .priority(priority)
                .rejoinGraceSeconds(snapshot.rejoinGraceSeconds)
                .pollIntervalSeconds(resolvePollIntervalSeconds(displayRank, snapshot.totalWaiting))
                .status("WAITING")
                .build();
    }

    private QueueStatusSnapshot readQueueStatusSnapshot(String userId) {
        List<Object> values = redisTemplate.executePipelined(new SessionCallback<Object>() {
            @Override
            @SuppressWarnings({"rawtypes", "unchecked"})
            public <K, V> Object execute(RedisOperations<K, V> operations) {
                RedisOperations rawOperations = operations;
                rawOperations.hasKey(QUEUE_BLOCK_PREFIX + userId);
                rawOperations.opsForSet().isMember(ACTIVE_KEY, userId);
                rawOperations.opsForZSet().rank(WAITING_KEY, userId);
                rawOperations.opsForZSet().zCard(WAITING_KEY);
                rawOperations.opsForZSet().score(WAITING_KEY, userId);
                rawOperations.getExpire(RESUME_SCORE_PREFIX + userId, TimeUnit.SECONDS);
                return null;
            }
        });

        if (values == null || values.size() < 6) {
            return readQueueStatusSnapshotIndividually(userId);
        }

        return new QueueStatusSnapshot(
                toBoolean(values.get(0)),
                toBoolean(values.get(1)),
                toLongObject(values.get(2)),
                toLong(values.get(3)),
                toDoubleObject(values.get(4)),
                toGraceSeconds(values.get(5))
        );
    }

    private QueueStatusSnapshot readQueueStatusSnapshotIndividually(String userId) {
        Double waitingScore = redisTemplate.opsForZSet().score(WAITING_KEY, userId);
        return new QueueStatusSnapshot(
                isQueueBlocked(userId),
                Boolean.TRUE.equals(redisTemplate.opsForSet().isMember(ACTIVE_KEY, userId)),
                redisTemplate.opsForZSet().rank(WAITING_KEY, userId),
                redisTemplate.opsForZSet().zCard(WAITING_KEY),
                waitingScore,
                resolveGraceSeconds(userId)
        );
    }

    public void allowEntry(int count) {
        if (count <= 0) {
            return;
        }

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
                .filter(userId -> {
                    if (isQueueBlocked(userId)) {
                        evictBlockedUser(userId);
                        return false;
                    }
                    return true;
                })
                .sorted(Comparator.comparingDouble(userId -> effectiveQueueScore(userId, now)))
                .limit(permitCount)
                .collect(Collectors.toList()));

        promoteSelectedUsers(selected, now);
        for (String userId : selected) {
            log.info("[QUEUE] allowed entry. actorType={}, actorHash={}", queueActorType(userId), queueActorHash(userId));
        }
    }

    private void promoteSelectedUsers(List<String> selected, long now) {
        if (selected.isEmpty()) {
            return;
        }

        redisTemplate.executePipelined(new SessionCallback<Object>() {
            @Override
            @SuppressWarnings({"rawtypes", "unchecked"})
            public <K, V> Object execute(RedisOperations<K, V> operations) {
                RedisOperations rawOperations = operations;
                for (String userId : selected) {
                    rawOperations.opsForSet().add(ACTIVE_KEY, userId);
                    rawOperations.opsForZSet().remove(WAITING_KEY, userId);
                    rawOperations.opsForZSet().add(ACTIVE_EXPIRES_KEY, userId, now + (ACTIVE_TTL_SEC * 1000.0));
                    rawOperations.delete(RESUME_SCORE_PREFIX + userId);
                }
                return null;
            }
        });
    }

    public void leaveQueue(String userId) {
        redisTemplate.opsForSet().remove(ACTIVE_KEY, userId);
        redisTemplate.opsForZSet().remove(WAITING_KEY, userId);
        redisTemplate.opsForZSet().remove(ACTIVE_EXPIRES_KEY, userId);
        redisTemplate.delete(RESUME_SCORE_PREFIX + userId);
        log.info("[QUEUE] left queue. actorType={}, actorHash={}", queueActorType(userId), queueActorHash(userId));
    }

    private void cleanupExpiredActiveUsers() {
        long now = System.currentTimeMillis();
        Set<Object> expired = redisTemplate.opsForZSet()
                .rangeByScore(ACTIVE_EXPIRES_KEY, 0, now, 0, ACTIVE_CLEANUP_BATCH_SIZE);
        if (expired == null || expired.isEmpty()) {
            return;
        }

        List<String> expiredUserIds = expired.stream()
                .map(String::valueOf)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        removeExpiredActiveUsers(expiredUserIds);
        for (String userId : expiredUserIds) {
            log.info("[QUEUE] active session expired. actorType={}, actorHash={}", queueActorType(userId), queueActorHash(userId));
        }
    }

    private void removeExpiredActiveUsers(List<String> expiredUserIds) {
        if (expiredUserIds.isEmpty()) {
            return;
        }

        redisTemplate.executePipelined(new SessionCallback<Object>() {
            @Override
            @SuppressWarnings({"rawtypes", "unchecked"})
            public <K, V> Object execute(RedisOperations<K, V> operations) {
                RedisOperations rawOperations = operations;
                for (String userId : expiredUserIds) {
                    rawOperations.opsForSet().remove(ACTIVE_KEY, userId);
                    rawOperations.opsForZSet().remove(ACTIVE_EXPIRES_KEY, userId);
                }
                return null;
            }
        });
    }

    private long resolveJoinScore(String userId) {
        Object resumeValue = redisTemplate.opsForValue().get(RESUME_SCORE_PREFIX + userId);
        if (resumeValue instanceof Number) {
            long restored = ((Number) resumeValue).longValue();
            log.info("[QUEUE] restored queue score. actorType={}, actorHash={}", queueActorType(userId), queueActorHash(userId));
            return restored;
        }
        if (resumeValue instanceof String) {
            try {
                long restored = Long.parseLong((String) resumeValue);
                log.info("[QUEUE] restored queue score. actorType={}, actorHash={}", queueActorType(userId), queueActorHash(userId));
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

    private long resolveWaitedSeconds(Double score) {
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
            log.warn("[QUEUE-ANOMALY] metric={}, actorType={}, actorHash={}, count={}, zScore={}, limitExceeded={}, zScoreExceeded={}",
                    result.getMetric(),
                    queueActorType(result.getActorId()),
                    queueActorHash(result.getActorId()),
                    result.getCount(),
                    result.getZScore(),
                    result.isLimitExceeded(),
                    result.isZScoreExceeded());
        }
    }

    private boolean isQueueBlocked(String userId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(QUEUE_BLOCK_PREFIX + userId));
    }

    private boolean toBoolean(Object value) {
        return value instanceof Boolean && (Boolean) value;
    }

    private long toLong(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    private Long toLongObject(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : null;
    }

    private Double toDoubleObject(Object value) {
        return value instanceof Number ? ((Number) value).doubleValue() : null;
    }

    private long toGraceSeconds(Object value) {
        long ttl = toLong(value);
        return ttl < 0L ? 0L : ttl;
    }

    private void evictBlockedUser(String userId) {
        redisTemplate.opsForSet().remove(ACTIVE_KEY, userId);
        redisTemplate.opsForZSet().remove(WAITING_KEY, userId);
        redisTemplate.opsForZSet().remove(ACTIVE_EXPIRES_KEY, userId);
        redisTemplate.delete(RESUME_SCORE_PREFIX + userId);
    }

    private String queueActorType(String userId) {
        return userId != null && userId.startsWith("ANON:") ? "anonymous" : "member";
    }

    private String queueActorHash(String userId) {
        return Integer.toHexString(Objects.hashCode(userId));
    }

    private static class QueueStatusSnapshot {
        private final boolean queueBlocked;
        private final boolean active;
        private final Long zeroBasedRank;
        private final long totalWaiting;
        private final Double waitingScore;
        private final long rejoinGraceSeconds;

        private QueueStatusSnapshot(boolean queueBlocked,
                                    boolean active,
                                    Long zeroBasedRank,
                                    long totalWaiting,
                                    Double waitingScore,
                                    long rejoinGraceSeconds) {
            this.queueBlocked = queueBlocked;
            this.active = active;
            this.zeroBasedRank = zeroBasedRank;
            this.totalWaiting = totalWaiting;
            this.waitingScore = waitingScore;
            this.rejoinGraceSeconds = rejoinGraceSeconds;
        }
    }
}
