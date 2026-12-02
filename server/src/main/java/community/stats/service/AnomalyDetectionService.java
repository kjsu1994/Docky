package community.stats.service;

import community.stats.admin.AdminAnomalyService;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class AnomalyDetectionService {

    private static final DateTimeFormatter MINUTE_BUCKET = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
    private static final String BUCKET_PREFIX = "anomaly:bucket:";
    private static final String EWMA_PREFIX = "anomaly:ewma:";
    private static final String VAR_PREFIX = "anomaly:var:";
    private static final String EVENT_INDEX_KEY = "anomaly:events";
    private static final String EVENT_PREFIX = "anomaly:event:";

    private static final double EWMA_ALPHA = 0.2;
    private static final int RECENT_EVENT_LIMIT_MIN = 1;
    private static final int RECENT_EVENT_LIMIT_MAX = 200;
    private static final long EVENT_RETENTION_DAYS = 7L;
    private static final long EVENT_RETENTION_MILLIS = TimeUnit.DAYS.toMillis(EVENT_RETENTION_DAYS);
    private static final long EVENT_INDEX_MAX_SIZE = 1_000L;

    private final RedisTemplate<String, Object> redisTemplate;
    private final AdminAnomalyService adminAnomalyService;

    public DetectionResult evaluate(String metric, String actorId, long defaultHardLimitPerMinute) {
        AdminAnomalyService.RuleDecision rule = adminAnomalyService.resolveRule(metric, defaultHardLimitPerMinute, 3.0);
        if (!rule.isEnabled()) {
            return new DetectionResult(metric, actorId, 0L, 0.0, false, false, false);
        }

        String bucketKey = BUCKET_PREFIX + metric + ":" + actorId + ":" + LocalDateTime.now().format(MINUTE_BUCKET);
        Long currentCount = redisTemplate.opsForValue().increment(bucketKey);
        redisTemplate.expire(bucketKey, 120, TimeUnit.SECONDS);

        long count = currentCount == null ? 0L : currentCount;
        double ewma = readDouble(EWMA_PREFIX + metric, 0.0);
        double var = readDouble(VAR_PREFIX + metric, 1.0);

        double delta = count - ewma;
        double updatedEwma = (EWMA_ALPHA * count) + ((1 - EWMA_ALPHA) * ewma);
        double updatedVar = (EWMA_ALPHA * delta * delta) + ((1 - EWMA_ALPHA) * var);
        double std = Math.sqrt(Math.max(updatedVar, 1.0));
        double zScore = (count - updatedEwma) / std;

        redisTemplate.opsForValue().set(EWMA_PREFIX + metric, updatedEwma, 7, TimeUnit.DAYS);
        redisTemplate.opsForValue().set(VAR_PREFIX + metric, updatedVar, 7, TimeUnit.DAYS);

        boolean limitExceeded = count > rule.getHardLimitPerMinute();
        boolean zScoreExceeded = zScore >= rule.getZScoreThreshold();
        boolean suspicious = limitExceeded || zScoreExceeded;

        if (suspicious) {
            recordEvent(metric, actorId, count, zScore, rule.getHardLimitPerMinute(), limitExceeded, zScoreExceeded);
            // Redis 실시간 이벤트와 별개로 운영 사건함(Oracle)에 영속화해 추적 가능하게 만든다.
            adminAnomalyService.registerIncident(metric, actorId, count, zScore, rule.getHardLimitPerMinute(), limitExceeded, zScoreExceeded);
        }

        return new DetectionResult(metric, actorId, count, zScore, suspicious, limitExceeded, zScoreExceeded);
    }

    @SuppressWarnings("unchecked")
    public List<AnomalyEvent> getRecentEvents(int limit) {
        int safeLimit = normalizeRecentEventLimit(limit);
        Set<Object> ids = redisTemplate.opsForZSet().reverseRange(EVENT_INDEX_KEY, 0, safeLimit - 1L);
        List<AnomalyEvent> events = new ArrayList<>();
        if (ids == null || ids.isEmpty()) {
            return events;
        }

        List<String> idList = new ArrayList<>(ids.size());
        for (Object idObj : ids) {
            idList.add(String.valueOf(idObj));
        }

        // 최대 200건의 순차 HGETALL N+1 호출을 단일 파이프라인으로 통합한다.
        List<Object> pipelinedRows = redisTemplate.executePipelined(new SessionCallback<Object>() {
            @Override
            @SuppressWarnings("rawtypes")
            public <K, V> Object execute(RedisOperations<K, V> operations) {
                RedisOperations rawOperations = operations;
                for (String id : idList) {
                    rawOperations.opsForHash().entries(EVENT_PREFIX + id);
                }
                return null;
            }
        });
        boolean usePipelined = pipelinedRows != null && pipelinedRows.size() == idList.size();

        for (int i = 0; i < idList.size(); i++) {
            String id = idList.get(i);
            Map<Object, Object> row = usePipelined
                    ? (Map<Object, Object>) pipelinedRows.get(i)
                    : redisTemplate.opsForHash().entries(EVENT_PREFIX + id);
            if (row == null || row.isEmpty()) {
                redisTemplate.opsForZSet().remove(EVENT_INDEX_KEY, id);
                continue;
            }
            events.add(new AnomalyEvent(
                    String.valueOf(row.get("metric")),
                    String.valueOf(row.get("actorId")),
                    parseLong(row.get("count")),
                    parseDouble(row.get("zScore")),
                    parseLong(row.get("limit")),
                    parseBoolean(row.get("limitExceeded")),
                    parseBoolean(row.get("zScoreExceeded")),
                    String.valueOf(row.get("detectedAt"))
            ));
        }
        return events;
    }

    private void recordEvent(String metric,
                             String actorId,
                             long count,
                             double zScore,
                             long hardLimitPerMinute,
                             boolean limitExceeded,
                             boolean zScoreExceeded) {
        long now = System.currentTimeMillis();
        String eventId = now + ":" + metric + ":" + actorId;
        String eventKey = EVENT_PREFIX + eventId;

        Map<String, Object> fields = new LinkedHashMap<>(8);
        fields.put("metric", metric);
        fields.put("actorId", actorId);
        fields.put("count", count);
        fields.put("zScore", zScore);
        fields.put("limit", hardLimitPerMinute);
        fields.put("limitExceeded", limitExceeded);
        fields.put("zScoreExceeded", zScoreExceeded);
        fields.put("detectedAt", LocalDateTime.now().toString());
        // 8회 개별 HSET 대신 HSET/HMSET 1회(putAll)로 왕복을 줄인다.
        redisTemplate.opsForHash().putAll(eventKey, fields);
        redisTemplate.expire(eventKey, EVENT_RETENTION_DAYS, TimeUnit.DAYS);

        redisTemplate.opsForZSet().add(EVENT_INDEX_KEY, eventId, now);
        trimEventIndex(now);
        redisTemplate.expire(EVENT_INDEX_KEY, EVENT_RETENTION_DAYS, TimeUnit.DAYS);
    }

    private int normalizeRecentEventLimit(int limit) {
        return Math.min(Math.max(limit, RECENT_EVENT_LIMIT_MIN), RECENT_EVENT_LIMIT_MAX);
    }

    private void trimEventIndex(long now) {
        long oldestScore = Math.max(0L, now - EVENT_RETENTION_MILLIS);
        redisTemplate.opsForZSet().removeRangeByScore(EVENT_INDEX_KEY, 0, oldestScore);

        Long indexSize = redisTemplate.opsForZSet().zCard(EVENT_INDEX_KEY);
        if (indexSize != null && indexSize > EVENT_INDEX_MAX_SIZE) {
            redisTemplate.opsForZSet().removeRange(EVENT_INDEX_KEY, 0, indexSize - EVENT_INDEX_MAX_SIZE - 1);
        }
    }

    private double readDouble(String key, double defaultValue) {
        Object value = redisTemplate.opsForValue().get(key);
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (value instanceof String) {
            try {
                return Double.parseDouble((String) value);
            } catch (NumberFormatException ignored) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    private long parseLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value instanceof String) {
            try {
                return Long.parseLong((String) value);
            } catch (NumberFormatException ignored) {
                return 0L;
            }
        }
        return 0L;
    }

    private double parseDouble(Object value) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        if (value instanceof String) {
            try {
                return Double.parseDouble((String) value);
            } catch (NumberFormatException ignored) {
                return 0.0;
            }
        }
        return 0.0;
    }

    private boolean parseBoolean(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof String) {
            return Boolean.parseBoolean((String) value);
        }
        return false;
    }

    @Getter
    @AllArgsConstructor
    public static class DetectionResult {
        private String metric;
        private String actorId;
        private long count;
        private double zScore;
        private boolean suspicious;
        private boolean limitExceeded;
        private boolean zScoreExceeded;
    }

    @Getter
    @AllArgsConstructor
    public static class AnomalyEvent {
        private String metric;
        private String actorId;
        private long count;
        private double zScore;
        private long limit;
        private boolean limitExceeded;
        private boolean zScoreExceeded;
        private String detectedAt;
    }
}
