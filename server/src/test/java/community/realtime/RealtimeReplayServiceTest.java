package community.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.notification.service.OperationalAlertService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.RedisTemplate;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class RealtimeReplayServiceTest {

    @Test
    void recordsFanoutEnvelopeInBoundedTtlList() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ListOperations<String, Object> listOperations = mock(ListOperations.class);
        when(redisTemplate.opsForList()).thenReturn(listOperations);
        RealtimeReplayService service = new RealtimeReplayService(redisTemplate, new ObjectMapper());
        RealtimeFanoutMessage message = message("m1", "/sub/game/catan/room/10", "{\"eventType\":\"GAME_ACTION\"}");
        String key = RealtimeReplayService.replayKey(message.getDestination());

        service.record(message);

        verify(listOperations).rightPush(eq(key), same(message));
        verify(listOperations).trim(eq(key), eq((long) -RealtimeReplayService.MAX_EVENTS_PER_DESTINATION), eq(-1L));
        verify(redisTemplate).expire(eq(key), eq(2L), eq(TimeUnit.HOURS));
    }

    @Test
    void returnsRecentEventsAfterRequestedMessageId() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ListOperations<String, Object> listOperations = mock(ListOperations.class);
        when(redisTemplate.opsForList()).thenReturn(listOperations);
        String destination = "/sub/game/catan/room/10";
        String key = RealtimeReplayService.replayKey(destination);
        when(listOperations.range(key, -3, -1)).thenReturn(List.of(
                message("m1", destination, "{\"eventType\":\"STARTED\"}"),
                message("m2", destination, "{\"eventType\":\"ACTION\",\"turn\":2}"),
                message("m3", destination, "{\"eventType\":\"FINISHED\"}")
        ));
        RealtimeReplayService service = new RealtimeReplayService(redisTemplate, new ObjectMapper());

        RealtimeReplayDto.Response response = service.recent(destination, 3, "m1");

        assertThat(response.getDestination()).isEqualTo(destination);
        assertThat(response.getAfterMessageIdFound()).isTrue();
        assertThat(response.getFullSyncRequired()).isFalse();
        assertThat(response.getReturnedCount()).isEqualTo(2);
        assertThat(response.getEvents()).extracting(RealtimeReplayDto.Event::getMessageId).containsExactly("m2", "m3");
        assertThat(response.getEvents().get(0).getPayload())
                .isInstanceOf(Map.class)
                .extracting(payload -> ((Map<?, ?>) payload).get("turn"))
                .isEqualTo(2);
    }

    @Test
    void marksFullSyncRequiredWhenAfterMessageIdIsOutsideWindow() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ListOperations<String, Object> listOperations = mock(ListOperations.class);
        when(redisTemplate.opsForList()).thenReturn(listOperations);
        String destination = "/sub/game/catan/room/10";
        String key = RealtimeReplayService.replayKey(destination);
        when(listOperations.range(key, -2, -1)).thenReturn(List.of(
                message("m2", destination, "{\"eventType\":\"ACTION\"}"),
                message("m3", destination, "{\"eventType\":\"FINISHED\"}")
        ));
        RealtimeOperationsService realtimeOperationsService = mock(RealtimeOperationsService.class);
        RealtimeReplayService service = new RealtimeReplayService(
                redisTemplate,
                new ObjectMapper(),
                null,
                realtimeOperationsService
        );

        RealtimeReplayDto.Response response = service.recent(destination, 2, "m1");

        assertThat(response.getAfterMessageIdFound()).isFalse();
        assertThat(response.getFullSyncRequired()).isTrue();
        assertThat(response.getReturnedCount()).isZero();
        assertThat(response.getEvents()).isEmpty();
        verify(realtimeOperationsService).recordReplayFullSyncRequired(destination);
    }

    @Test
    void doesNotRequireFullSyncWhenNoAfterMessageIdWasRequested() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ListOperations<String, Object> listOperations = mock(ListOperations.class);
        when(redisTemplate.opsForList()).thenReturn(listOperations);
        String destination = "/sub/game/catan/room/10";
        String key = RealtimeReplayService.replayKey(destination);
        when(listOperations.range(key, -2, -1)).thenReturn(List.of(
                message("m2", destination, "{\"eventType\":\"ACTION\"}")
        ));
        RealtimeReplayService service = new RealtimeReplayService(redisTemplate, new ObjectMapper());

        RealtimeReplayDto.Response response = service.recent(destination, 2, null);

        assertThat(response.getAfterMessageId()).isNull();
        assertThat(response.getAfterMessageIdFound()).isNull();
        assertThat(response.getFullSyncRequired()).isFalse();
        assertThat(response.getEvents()).extracting(RealtimeReplayDto.Event::getMessageId).containsExactly("m2");
    }

    @Test
    void rejectsUnsupportedReplayDestinationsBeforeRedisRead() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        RealtimeReplayService service = new RealtimeReplayService(redisTemplate, new ObjectMapper());

        assertThatThrownBy(() -> service.recent("/sub/admin/notifications", 10, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.recent("/sub/game/not-a-game/room/10", 10, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.recent("/sub/game/arena/room/14", 10, null))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(redisTemplate);
    }

    @Test
    void ignoresUnsupportedReplayRecordDestinations() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        RealtimeOperationsService realtimeOperationsService = mock(RealtimeOperationsService.class);
        RealtimeReplayService service = new RealtimeReplayService(
                redisTemplate,
                new ObjectMapper(),
                null,
                realtimeOperationsService
        );

        service.record(message("m1", "/sub/admin/notifications", "{}"));
        service.record(message("m2", "/sub/game/not-a-game/room/10", "{}"));
        service.record(message("m3", "/sub/game/arena/room/14", "{}"));

        verifyNoInteractions(redisTemplate, realtimeOperationsService);
    }

    @Test
    void recordFailureAlertsWithoutThrowing() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ListOperations<String, Object> listOperations = mock(ListOperations.class);
        OperationalAlertService operationalAlertService = mock(OperationalAlertService.class);
        when(redisTemplate.opsForList()).thenReturn(listOperations);
        doThrow(new IllegalStateException("redis unavailable"))
                .when(listOperations)
                .rightPush(eq(RealtimeReplayService.replayKey("/sub/game/catan/room/10")),
                        org.mockito.ArgumentMatchers.any());
        RealtimeReplayService service = new RealtimeReplayService(redisTemplate, new ObjectMapper(), operationalAlertService);

        service.record(message("m1", "/sub/game/catan/room/10", "{}"));

        verify(operationalAlertService).notifyRealtimeFanoutFailure(
                eq("replay-record"),
                eq("/sub/game/catan/room/10"),
                org.mockito.ArgumentMatchers.any(IllegalStateException.class)
        );
    }

    @Test
    void readFailureWithCursorMarksFullSyncRequiredWithoutThrowing() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ListOperations<String, Object> listOperations = mock(ListOperations.class);
        OperationalAlertService operationalAlertService = mock(OperationalAlertService.class);
        when(redisTemplate.opsForList()).thenReturn(listOperations);
        String destination = "/sub/chat/room/3";
        doThrow(new IllegalStateException("redis unavailable"))
                .when(listOperations)
                .range(eq(RealtimeReplayService.replayKey(destination)), eq(-10L), eq(-1L));
        RealtimeOperationsService realtimeOperationsService = mock(RealtimeOperationsService.class);
        RealtimeReplayService service = new RealtimeReplayService(
                redisTemplate,
                new ObjectMapper(),
                operationalAlertService,
                realtimeOperationsService
        );

        RealtimeReplayDto.Response response = service.recent(destination, 10, "m1");

        assertThat(response.getAfterMessageIdFound()).isFalse();
        assertThat(response.getFullSyncRequired()).isTrue();
        assertThat(response.getEvents()).isEmpty();
        verify(realtimeOperationsService).recordReplayReadFailure(
                eq(destination),
                org.mockito.ArgumentMatchers.any(IllegalStateException.class)
        );
        verify(realtimeOperationsService).recordReplayFullSyncRequired(destination);
        verify(operationalAlertService).notifyRealtimeFanoutFailure(
                eq("replay-read"),
                eq(destination),
                org.mockito.ArgumentMatchers.any(IllegalStateException.class)
        );
    }

    @Test
    void recordsReplayOperationalMetrics() {
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ListOperations<String, Object> listOperations = mock(ListOperations.class);
        RealtimeOperationsService realtimeOperationsService = mock(RealtimeOperationsService.class);
        when(redisTemplate.opsForList()).thenReturn(listOperations);
        RealtimeReplayService service = new RealtimeReplayService(
                redisTemplate,
                new ObjectMapper(),
                null,
                realtimeOperationsService
        );

        service.record(message("m1", "/sub/chat/room/3", "{}"));

        verify(realtimeOperationsService).recordReplayRecordSuccess("/sub/chat/room/3");
    }

    private RealtimeFanoutMessage message(String id, String destination, String payloadJson) {
        return new RealtimeFanoutMessage(destination, payloadJson, id, "2026-06-14T00:00:00Z", "test-node");
    }
}
