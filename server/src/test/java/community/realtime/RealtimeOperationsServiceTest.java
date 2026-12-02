package community.realtime;

import community.admin.notification.service.OperationalAlertService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.RedisTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings({"unchecked", "rawtypes"})
class RealtimeOperationsServiceTest {

    @Test
    void recordsCountersInMinuteBucketWithRouteNormalization() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        HashOperations hashOperations = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        RealtimeOperationsService service = service(redisTemplate, meterRegistry);

        service.recordPublishSuccess("/sub/chat/room/11");

        verify(hashOperations).increment("realtime:ops:202606141430", "publish|success|chat.room", 1L);
        verify(redisTemplate).expire("realtime:ops:202606141430", 72L, TimeUnit.HOURS);
        assertThat(meterRegistry.find("realtime.operation.events")
                .tag("operation", "publish")
                .tag("outcome", "success")
                .tag("route", "chat.room")
                .counter()
                .count()).isEqualTo(1.0);
    }

    @Test
    void recordsRoomLockContentionWithBoundedGameRoute() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        HashOperations hashOperations = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        RealtimeOperationsService service = service(redisTemplate, meterRegistry);

        service.recordRoomLockBusy("las-vegas");

        verify(hashOperations).increment("realtime:ops:202606141430", "room_lock|busy|game.las-vegas.room", 1L);
        assertThat(meterRegistry.find("realtime.operation.events")
                .tag("operation", "room_lock")
                .tag("outcome", "busy")
                .tag("route", "game.las-vegas.room")
                .counter()
                .count()).isEqualTo(1.0);
    }

    @Test
    void recordsRejectedClientStompAttemptsWithBoundedRoutes() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        HashOperations hashOperations = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        RealtimeOperationsService service = service(redisTemplate, meterRegistry);

        service.recordClientSendRejected("/sub/chat/room/11");
        service.recordClientSubscribeRejected("/queue/admin");

        verify(hashOperations).increment("realtime:ops:202606141430", "client_send|rejected|chat.room", 1L);
        verify(hashOperations).increment("realtime:ops:202606141430", "client_subscribe|rejected|other", 1L);
        assertThat(meterRegistry.find("realtime.operation.events")
                .tag("operation", "client_send")
                .tag("outcome", "rejected")
                .tag("route", "chat.room")
                .counter()
                .count()).isEqualTo(1.0);
        assertThat(meterRegistry.find("realtime.operation.events")
                .tag("operation", "client_subscribe")
                .tag("outcome", "rejected")
                .tag("route", "other")
                .counter()
                .count()).isEqualTo(1.0);
    }

    @Test
    void summaryAggregatesRecentBucketsAndLastFailure() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        HashOperations hashOperations = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        when(hashOperations.entries("realtime:ops:202606141430")).thenReturn(Map.of(
                "publish|success|chat.room", 2L,
                "receive|success|game.catan.room", "3"
        ));
        when(hashOperations.entries("realtime:ops:202606141429")).thenReturn(Map.of(
                "replay_read|failure|game.catan.room", 1L,
                "replay_sync|full_sync_required|game.catan.room", 2L,
                "room_lock|busy|game.catan.room", 4L
        ));
        when(hashOperations.entries("realtime:ops:last-failure")).thenReturn(Map.of(
                "operation", "replay_read",
                "route", "game.catan.room",
                "errorType", "RedisConnectionFailureException",
                "occurredAt", "2026-06-14T14:30:00+09:00"
        ));
        RealtimeOperationsService service = service(redisTemplate);

        RealtimeOperationsDto.SummaryResponse response = service.summary(2);

        assertThat(response.getRedisAvailable()).isTrue();
        assertThat(response.getTotalEvents()).isEqualTo(12L);
        assertThat(response.getNonSuccessEvents()).isEqualTo(7L);
        assertThat(response.getFullSyncRequiredEvents()).isEqualTo(2L);
        assertThat(response.getCounters())
                .extracting(RealtimeOperationsDto.Counter::getOperation,
                        RealtimeOperationsDto.Counter::getOutcome,
                        RealtimeOperationsDto.Counter::getRoute,
                        RealtimeOperationsDto.Counter::getCount)
                .contains(
                        org.assertj.core.groups.Tuple.tuple("publish", "success", "chat.room", 2L),
                        org.assertj.core.groups.Tuple.tuple("receive", "success", "game.catan.room", 3L),
                        org.assertj.core.groups.Tuple.tuple("replay_read", "failure", "game.catan.room", 1L),
                        org.assertj.core.groups.Tuple.tuple("replay_sync", "full_sync_required", "game.catan.room", 2L),
                        org.assertj.core.groups.Tuple.tuple("room_lock", "busy", "game.catan.room", 4L)
                );
        assertThat(response.getLastFailure().getOperation()).isEqualTo("replay_read");
        assertThat(response.getLastFailure().getErrorType()).isEqualTo("RedisConnectionFailureException");
    }

    @Test
    void summaryRecordsSuccessfulReadMetricForPrometheus() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        HashOperations hashOperations = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        RealtimeOperationsService service = service(redisTemplate, meterRegistry);

        RealtimeOperationsDto.SummaryResponse response = service.summary(1);

        assertThat(response.getRedisAvailable()).isTrue();
        assertThat(meterRegistry.find("realtime.operation.summary.reads")
                .tag("outcome", "success")
                .tag("error_type", "none")
                .counter()
                .count()).isEqualTo(1.0);
    }

    @Test
    void summaryReturnsUnavailablePayloadWhenRedisReadFails() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        HashOperations hashOperations = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        doThrow(new IllegalStateException("redis down"))
                .when(hashOperations)
                .entries(anyString());
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        OperationalAlertService operationalAlertService = mock(OperationalAlertService.class);
        RealtimeOperationsService service = service(redisTemplate, meterRegistry, operationalAlertService);

        RealtimeOperationsDto.SummaryResponse response = service.summary(60);

        assertThat(response.getRedisAvailable()).isFalse();
        assertThat(response.getReadError()).isEqualTo("IllegalStateException");
        assertThat(response.getTotalEvents()).isZero();
        assertThat(response.getNonSuccessEvents()).isZero();
        assertThat(response.getFullSyncRequiredEvents()).isZero();
        assertThat(response.getCounters()).isEmpty();
        assertThat(meterRegistry.find("realtime.operation.summary.reads")
                .tag("outcome", "failure")
                .tag("error_type", "IllegalStateException")
                .counter()
                .count()).isEqualTo(1.0);
        verify(operationalAlertService).notifyRealtimeOperationsSummaryFailure(eq(60), any(IllegalStateException.class));
    }

    @Test
    void recordsReplayFullSyncRequiredAsNonSuccessOperationalSignal() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        HashOperations hashOperations = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOperations);
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        RealtimeOperationsService service = service(redisTemplate, meterRegistry);

        service.recordReplayFullSyncRequired("/sub/game/no-thanks/room/20");

        verify(hashOperations).increment("realtime:ops:202606141430", "replay_sync|full_sync_required|game.no-thanks.room", 1L);
        assertThat(meterRegistry.find("realtime.operation.events")
                .tag("operation", "replay_sync")
                .tag("outcome", "full_sync_required")
                .tag("route", "game.no-thanks.room")
                .counter()
                .count()).isEqualTo(1.0);
    }

    @Test
    void routeNormalizationBoundsCardinality() {
        assertThat(RealtimeOperationsService.routeOf("/sub/chat/room/123")).isEqualTo("chat.room");
        assertThat(RealtimeOperationsService.routeOf("/sub/game/catan/room/10/chat")).isEqualTo("game.catan.chat");
        assertThat(RealtimeOperationsService.routeOf("/sub/game/video/good-etc/room/9/signal")).isEqualTo("game.video.good-etc.signal");
        assertThat(RealtimeOperationsService.routeOf("/queue/admin")).isEqualTo("other");
    }

    private RealtimeOperationsService service(RedisTemplate<String, Object> redisTemplate) {
        return service(redisTemplate, null);
    }

    private RealtimeOperationsService service(RedisTemplate<String, Object> redisTemplate,
                                              SimpleMeterRegistry meterRegistry) {
        return service(redisTemplate, meterRegistry, null);
    }

    private RealtimeOperationsService service(RedisTemplate<String, Object> redisTemplate,
                                              SimpleMeterRegistry meterRegistry,
                                              OperationalAlertService operationalAlertService) {
        Clock clock = Clock.fixed(Instant.parse("2026-06-14T05:30:30Z"), ZoneId.of("Asia/Seoul"));
        return new RealtimeOperationsService(redisTemplate, clock, meterRegistry, operationalAlertService);
    }
}
