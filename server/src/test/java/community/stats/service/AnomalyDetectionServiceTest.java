package community.stats.service;

import community.stats.admin.AdminAnomalyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class AnomalyDetectionServiceTest {

    private RedisTemplate<String, Object> redisTemplate;
    private ValueOperations<String, Object> valueOperations;
    private HashOperations<String, Object, Object> hashOperations;
    private ZSetOperations<String, Object> zSetOperations;
    private AdminAnomalyService adminAnomalyService;
    private AnomalyDetectionService service;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(RedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        hashOperations = mock(HashOperations.class);
        zSetOperations = mock(ZSetOperations.class);
        adminAnomalyService = mock(AdminAnomalyService.class);
        service = new AnomalyDetectionService(redisTemplate, adminAnomalyService);

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
    }

    @Test
    void suspiciousEventsTrimRedisIndexByAgeAndSize() {
        when(adminAnomalyService.resolveRule("queue.join", 1L, 3.0))
                .thenReturn(new AdminAnomalyService.RuleDecision(1L, 100.0, true));
        when(valueOperations.increment(startsWith("anomaly:bucket:queue.join:member-1:"))).thenReturn(2L);
        when(valueOperations.get(anyString())).thenReturn(null);
        when(zSetOperations.zCard("anomaly:events")).thenReturn(1_002L);

        AnomalyDetectionService.DetectionResult result = service.evaluate("queue.join", "member-1", 1L);

        assertThat(result.isSuspicious()).isTrue();
        verify(zSetOperations).add(eq("anomaly:events"), contains(":queue.join:member-1"), anyDouble());
        verify(zSetOperations).removeRangeByScore(eq("anomaly:events"), eq(0.0), anyDouble());
        verify(zSetOperations).removeRange("anomaly:events", 0, 1);
        verify(redisTemplate).expire(startsWith("anomaly:event:"), eq(7L), eq(TimeUnit.DAYS));
        verify(redisTemplate).expire("anomaly:events", 7L, TimeUnit.DAYS);
        verify(adminAnomalyService).registerIncident("queue.join", "member-1", 2L, result.getZScore(), 1L, true, false);
    }

    @Test
    void recentEventsClampManualLimitsToPublicBoundary() {
        when(zSetOperations.reverseRange("anomaly:events", 0, 199)).thenReturn(Set.of());

        assertThat(service.getRecentEvents(10_000)).isEmpty();

        verify(zSetOperations).reverseRange("anomaly:events", 0, 199);
    }

    @Test
    void recentEventsNormalizeInvalidLimitToOneItemWindow() {
        when(zSetOperations.reverseRange("anomaly:events", 0, 0)).thenReturn(Set.of());

        assertThat(service.getRecentEvents(0)).isEmpty();

        verify(zSetOperations).reverseRange("anomaly:events", 0, 0);
    }

    @Test
    void recentEventsDropIndexRowsWhoseEventHashExpired() {
        when(zSetOperations.reverseRange("anomaly:events", 0, 19)).thenReturn(Set.of("missing-event", "live-event"));
        when(hashOperations.entries("anomaly:event:missing-event")).thenReturn(Map.of());
        when(hashOperations.entries("anomaly:event:live-event")).thenReturn(Map.of(
                "metric", "login.attempt",
                "actorId", "member-7",
                "count", 8L,
                "zScore", 4.5,
                "limit", 5L,
                "limitExceeded", true,
                "zScoreExceeded", true,
                "detectedAt", "2026-06-02T12:00:00"
        ));

        assertThat(service.getRecentEvents(20))
                .extracting(AnomalyDetectionService.AnomalyEvent::getMetric)
                .containsExactly("login.attempt");

        verify(zSetOperations).remove("anomaly:events", "missing-event");
    }
}
