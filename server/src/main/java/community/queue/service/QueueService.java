package community.queue.service;

import community.queue.config.QueueAdmissionProperties;
import community.queue.dto.QueueResponseDto;
import community.stats.service.AnomalyDetectionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    private final QueueAdmissionProperties queueAdmissionProperties;

    private static final String WAITING_KEY = "queue:waiting";
    private static final String ACTIVE_KEY = "queue:active";
    private static final String ACTIVE_EXPIRES_KEY = "queue:active:expires";
    private static final String RESUME_SCORE_PREFIX = "queue:resume:score:";
    private static final String QUEUE_BLOCK_PREFIX = "queue:block:user:";

    public QueueResponseDto joinQueue(String userId) {
        cleanupExpiredActiveUsers();
        detectAndLogAnomaly("queue.join", userId, 30);
        QueueStatusSnapshot snapshot = readQueueStatusSnapshot(userId);

        if (snapshot.queueBlocked) {
            evictBlockedUser(userId);
            return blockedResponse(userId, snapshot.totalWaiting);
        }

        if (snapshot.active) {
            return allowedResponse(userId, snapshot.totalWaiting, snapshot.rejoinGraceSeconds);
        }

        if (queueAdmissionProperties.isOff()) {
            return allowImmediateEntry(userId, snapshot.totalWaiting, snapshot.zeroBasedRank != null);
        }

        if (snapshot.zeroBasedRank != null) {
            if (snapshot.waitingScore != null) {
                saveResumeScore(userId, snapshot.waitingScore.longValue());
            }
            return waitingResponse(userId, snapshot);
        }

        if (shouldAllowImmediateEntry(snapshot.totalWaiting)) {
            return allowImmediateEntry(userId, snapshot.totalWaiting, false);
        }

        long joinScore = resolveJoinScore(userId);
        redisTemplate.opsForZSet().add(WAITING_KEY, userId, joinScore);
        saveResumeScore(userId, joinScore);

        log.info("[QUEUE] joined waiting queue. actorType={}, actorHash={}", queueActorType(userId), queueActorHash(userId));
        // 재귀적으로 getQueueStatus를 호출해 cleanup/이상징후/스냅샷을 2회 실행하지 않고 방금 추가한 대기 스냅샷만 1회 읽는다.
        return waitingResponse(userId, readQueueStatusSnapshot(userId));
    }

    public QueueResponseDto getQueueStatus(String userId) {
        cleanupExpiredActiveUsers();
        detectAndLogAnomaly("queue.status", userId, 120);
        QueueStatusSnapshot snapshot = readQueueStatusSnapshot(userId);

        if (snapshot.queueBlocked) {
            evictBlockedUser(userId);
            return blockedResponse(userId, snapshot.totalWaiting);
        }

        if (snapshot.active) {
            return allowedResponse(userId, snapshot.totalWaiting, snapshot.rejoinGraceSeconds);
        }

        if (queueAdmissionProperties.isOff()) {
            return allowImmediateEntry(userId, snapshot.totalWaiting, snapshot.zeroBasedRank != null);
        }

        if (snapshot.zeroBasedRank == null) {
            if (shouldAllowImmediateEntry(snapshot.totalWaiting)) {
                return allowImmediateEntry(userId, snapshot.totalWaiting, false);
            }
            // 미진입 상태에서 joinQueue -> getQueueStatus로 3중 증폭되는 호출을 막고 즉시 대기열 등록 후 스냅샷 1회만 조회한다.
            long joinScore = resolveJoinScore(userId);
            redisTemplate.opsForZSet().add(WAITING_KEY, userId, joinScore);
            saveResumeScore(userId, joinScore);
            log.info("[QUEUE] joined waiting queue. actorType={}, actorHash={}", queueActorType(userId), queueActorHash(userId));
            return waitingResponse(userId, readQueueStatusSnapshot(userId));
        }

        return waitingResponse(userId, snapshot);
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
        Long totalWaiting = redisTemplate.opsForZSet().zCard(WAITING_KEY);
        return new QueueStatusSnapshot(
                isQueueBlocked(userId),
                Boolean.TRUE.equals(redisTemplate.opsForSet().isMember(ACTIVE_KEY, userId)),
                redisTemplate.opsForZSet().rank(WAITING_KEY, userId),
                totalWaiting == null ? 0L : totalWaiting,
                waitingScore,
                resolveGraceSeconds(userId)
        );
    }

    private boolean shouldAllowImmediateEntry(long totalWaiting) {
        if (queueAdmissionProperties.isForced()) {
            return false;
        }
        if (queueAdmissionProperties.isOff()) {
            return true;
        }

        Long activeCount = redisTemplate.opsForSet().size(ACTIVE_KEY);
        long currentActive = activeCount == null ? 0L : activeCount;
        return totalWaiting <= 0L && currentActive < queueAdmissionProperties.getMaxActiveUsers();
    }

    private QueueResponseDto allowImmediateEntry(String userId, long totalWaiting, boolean wasWaiting) {
        long now = System.currentTimeMillis();
        redisTemplate.opsForSet().add(ACTIVE_KEY, userId);
        redisTemplate.opsForZSet().remove(WAITING_KEY, userId);
        redisTemplate.opsForZSet().add(ACTIVE_EXPIRES_KEY, userId, now + (queueAdmissionProperties.getActiveTtlSeconds() * 1000.0));
        redisTemplate.delete(RESUME_SCORE_PREFIX + userId);
        log.info("[QUEUE] allowed entry without waiting. mode={}, actorType={}, actorHash={}",
                queueAdmissionProperties.getMode(), queueActorType(userId), queueActorHash(userId));
        long remainingWaiting = wasWaiting ? Math.max(0L, totalWaiting - 1L) : totalWaiting;
        return allowedResponse(userId, remainingWaiting, 0L);
    }

    private QueueResponseDto allowedResponse(String userId, long totalWaiting, long rejoinGraceSeconds) {
        return QueueResponseDto.builder()
                .userId(userId)
                .rank(-1L)
                .totalWaiting(totalWaiting)
                .expectedTime(0L)
                .waitedSeconds(0L)
                .priority("NORMAL")
                .rejoinGraceSeconds(rejoinGraceSeconds)
                .pollIntervalSeconds(0L)
                .status("ALLOWED")
                .build();
    }

    private QueueResponseDto blockedResponse(String userId, long totalWaiting) {
        return QueueResponseDto.builder()
                .userId(userId)
                .rank(-1L)
                .totalWaiting(totalWaiting)
                .expectedTime(0L)
                .waitedSeconds(0L)
                .priority("BLOCKED")
                .rejoinGraceSeconds(0L)
                .pollIntervalSeconds(0L)
                .status("BLOCKED")
                .build();
    }

    private QueueResponseDto waitingResponse(String userId, QueueStatusSnapshot snapshot) {
        long displayRank = snapshot.zeroBasedRank + 1;
        long waitedSeconds = resolveWaitedSeconds(snapshot.waitingScore);
        long expectedTime = snapshot.zeroBasedRank * queueAdmissionProperties.getAverageProcessSeconds();
        String priority = waitedSeconds >= queueAdmissionProperties.getStarvationWaitSeconds() ? "STARVING" : "NORMAL";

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

    public void allowEntry(int count) {
        if (count <= 0) {
            return;
        }

        cleanupExpiredActiveUsers();

        Long activeCount = redisTemplate.opsForSet().size(ACTIVE_KEY);
        long currentActive = activeCount == null ? 0L : activeCount;
        long availableSlots = Math.max(0, queueAdmissionProperties.getMaxActiveUsers() - currentActive);
        if (availableSlots == 0) {
            return;
        }

        int permitCount = (int) Math.min(count, availableSlots);
        int candidateWindow = Math.max(permitCount * 3, permitCount);

        // rangeWithScores로 후보와 점수를 1회 Redis 호출로 함께 읽어 정렬 중 O(M log M) ZSCORE 왕복을 제거한다.
        Map<String, Double> candidateScores = fetchWaitingCandidatesWithScores(candidateWindow);
        if (candidateScores.isEmpty()) {
            return;
        }

        long now = System.currentTimeMillis();
        List<String> candidateIds = new ArrayList<>(candidateScores.keySet());
        Map<String, Boolean> blockedMap = fetchBlockedFlags(candidateIds);
        List<String> openCandidates = new ArrayList<>(candidateIds.size());
        for (String userId : candidateIds) {
            if (Boolean.TRUE.equals(blockedMap.get(userId))) {
                evictBlockedUser(userId);
            } else {
                openCandidates.add(userId);
            }
        }

        // 정렬 전에 유효 점수를 미리 계산해 비교 중 추가 Redis 호출이 발생하지 않게 한다.
        Map<String, Double> effectiveScores = new LinkedHashMap<>(openCandidates.size());
        for (String userId : openCandidates) {
            Double rawScore = candidateScores.get(userId);
            if (rawScore == null) {
                rawScore = redisTemplate.opsForZSet().score(WAITING_KEY, userId);
            }
            effectiveScores.put(userId, effectiveQueueScore(rawScore, now));
        }

        List<String> selected = openCandidates.stream()
                .sorted(Comparator.comparingDouble(userId -> effectiveScores.getOrDefault(userId, Double.MAX_VALUE)))
                .limit(permitCount)
                .collect(Collectors.toList());

        promoteSelectedUsers(selected, now);
        for (String userId : selected) {
            log.info("[QUEUE] allowed entry. actorType={}, actorHash={}", queueActorType(userId), queueActorHash(userId));
        }
    }

    private Map<String, Double> fetchWaitingCandidatesWithScores(int candidateWindow) {
        Map<String, Double> scores = new LinkedHashMap<>();
        Set<ZSetOperations.TypedTuple<Object>> tuples =
                redisTemplate.opsForZSet().rangeWithScores(WAITING_KEY, 0, candidateWindow - 1);
        if (tuples != null && !tuples.isEmpty()) {
            for (ZSetOperations.TypedTuple<Object> tuple : tuples) {
                if (tuple == null || tuple.getValue() == null) {
                    continue;
                }
                scores.put(String.valueOf(tuple.getValue()), tuple.getScore());
            }
            return scores;
        }
        Set<Object> fallbackCandidates = redisTemplate.opsForZSet().range(WAITING_KEY, 0, candidateWindow - 1);
        if (fallbackCandidates != null) {
            for (Object candidate : fallbackCandidates) {
                if (candidate != null) {
                    scores.put(String.valueOf(candidate), null);
                }
            }
        }
        return scores;
    }

    private Map<String, Boolean> fetchBlockedFlags(List<String> userIds) {
        Map<String, Boolean> result = new LinkedHashMap<>(userIds.size());
        if (userIds.isEmpty()) {
            return result;
        }
        List<Object> pipelined = redisTemplate.executePipelined(new SessionCallback<Object>() {
            @Override
            @SuppressWarnings({"rawtypes", "unchecked"})
            public <K, V> Object execute(RedisOperations<K, V> operations) {
                RedisOperations rawOperations = operations;
                for (String userId : userIds) {
                    rawOperations.hasKey(QUEUE_BLOCK_PREFIX + userId);
                }
                return null;
            }
        });
        if (pipelined != null && pipelined.size() == userIds.size()) {
            for (int i = 0; i < userIds.size(); i++) {
                result.put(userIds.get(i), Boolean.TRUE.equals(pipelined.get(i)));
            }
            return result;
        }
        for (String userId : userIds) {
            result.put(userId, isQueueBlocked(userId));
        }
        return result;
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
                    rawOperations.opsForZSet().add(ACTIVE_EXPIRES_KEY, userId, now + (queueAdmissionProperties.getActiveTtlSeconds() * 1000.0));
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
                .rangeByScore(ACTIVE_EXPIRES_KEY, 0, now, 0, queueAdmissionProperties.getActiveCleanupBatchSize());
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
        redisTemplate.opsForValue().set(RESUME_SCORE_PREFIX + userId, score, queueAdmissionProperties.getRejoinGraceSeconds(), TimeUnit.SECONDS);
    }

    private long resolveGraceSeconds(String userId) {
        Long ttl = redisTemplate.getExpire(RESUME_SCORE_PREFIX + userId, TimeUnit.SECONDS);
        return ttl == null || ttl < 0 ? 0L : ttl;
    }

    private long resolvePollIntervalSeconds(long rank, Long totalWaiting) {
        long total = totalWaiting == null ? 0L : totalWaiting;
        long min = queueAdmissionProperties.getMinPollIntervalSeconds();
        long max = queueAdmissionProperties.getMaxPollIntervalSeconds();
        if (rank <= 5) {
            return min;
        }
        if (total >= 100) {
            return max;
        }
        if (total >= 50) {
            return clampPollInterval(5L, min, max);
        }
        return clampPollInterval(3L, min, max);
    }

    private long clampPollInterval(long value, long min, long max) {
        return Math.min(Math.max(value, min), max);
    }

    private long resolveWaitedSeconds(Double score) {
        if (score == null) {
            return 0L;
        }
        long waitedMillis = Math.max(0L, System.currentTimeMillis() - score.longValue());
        return waitedMillis / 1000L;
    }

    private double effectiveQueueScore(Double rawScore, long nowMillis) {
        if (rawScore == null) {
            return Double.MAX_VALUE;
        }

        double effective = rawScore;
        long waitedMillis = Math.max(0L, nowMillis - rawScore.longValue());
        if (waitedMillis >= queueAdmissionProperties.getStarvationWaitSeconds() * 1000L) {
            effective -= queueAdmissionProperties.getStarvationBonusMillis();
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
