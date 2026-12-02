package community.admin.notification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class OperationalAlertServiceTest {

    @Test
    void notifyUnhandledExceptionCreatesDeduplicatedAdminNotification() {
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, Object> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(true);
        OperationalAlertService service = new OperationalAlertService(
                notificationService,
                redisTemplate,
                new ObjectMapper()
        );
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/members/1");
        request.setQueryString("token=secret");

        service.notifyUnhandledException(request, new IllegalStateException("boom"));

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(notificationService).createNotification(
                eq("UNHANDLED_EXCEPTION"),
                eq("HIGH"),
                eq("서버 오류가 발생했습니다."),
                anyString(),
                eq("/app/admin/anomalies"),
                payloadCaptor.capture()
        );
        assertThat(payloadCaptor.getValue()).contains("\"path\":\"/admin/members/1\"");
        assertThat(payloadCaptor.getValue()).doesNotContain("token=secret");
    }

    @Test
    void createDeduplicatedNotificationSkipsWhenDedupeKeyAlreadyExists() {
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, Object> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(false);
        OperationalAlertService service = new OperationalAlertService(
                notificationService,
                redisTemplate,
                new ObjectMapper()
        );

        service.createDeduplicatedNotification(
                "EVENT",
                "MEDIUM",
                "title",
                "message",
                "/app/admin/anomalies",
                null,
                "same-event",
                Duration.ofMinutes(5)
        );

        verify(notificationService, never()).createNotification(anyString(), anyString(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void notificationFailuresDoNotEscapeOperationalAlertPath() {
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, Object> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(true);
        doThrow(new IllegalStateException("database unavailable"))
                .when(notificationService)
                .createNotification(anyString(), anyString(), anyString(), anyString(), anyString(), any());
        OperationalAlertService service = new OperationalAlertService(
                notificationService,
                redisTemplate,
                new ObjectMapper()
        );

        service.notifyRealtimeFanoutFailure("publish", "/sub/game/catan/room/1", new IllegalStateException("redis"));

        verify(notificationService).createNotification(
                eq("REALTIME_FANOUT_FAILURE"),
                eq("MEDIUM"),
                anyString(),
                anyString(),
                eq("/app/admin/anomalies"),
                any()
        );
    }

    @Test
    void notifyRealtimeOperationsSummaryFailureCreatesDeduplicatedAdminNotification() {
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, Object> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(true);
        OperationalAlertService service = new OperationalAlertService(
                notificationService,
                redisTemplate,
                new ObjectMapper()
        );

        service.notifyRealtimeOperationsSummaryFailure(60, new IllegalStateException("redis down"));

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(notificationService).createNotification(
                eq("REALTIME_OPERATIONS_SUMMARY_FAILURE"),
                eq("MEDIUM"),
                eq("Realtime operations summary unavailable."),
                eq("window=60, exception=IllegalStateException"),
                eq("/app/admin"),
                payloadCaptor.capture()
        );
        assertThat(payloadCaptor.getValue()).contains("\"windowMinutes\":60");
        assertThat(payloadCaptor.getValue()).contains("\"exceptionType\":\"IllegalStateException\"");
    }

    @Test
    void notifyGameRoomLockFailureCreatesDeduplicatedAdminNotification() {
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, Object> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).thenReturn(true);
        OperationalAlertService service = new OperationalAlertService(
                notificationService,
                redisTemplate,
                new ObjectMapper()
        );

        service.notifyGameRoomLockFailure("las-vegas", "acquire", new IllegalStateException("redis"));

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(notificationService).createNotification(
                eq("GAME_ROOM_LOCK_FAILURE"),
                eq("MEDIUM"),
                eq("Game room lock failure detected."),
                anyString(),
                eq("/app/admin/anomalies"),
                payloadCaptor.capture()
        );
        assertThat(payloadCaptor.getValue()).contains("\"gameCode\":\"las-vegas\"");
        assertThat(payloadCaptor.getValue()).contains("\"stage\":\"acquire\"");
    }
}
