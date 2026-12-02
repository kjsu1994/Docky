package community.common.lock;

import community.admin.notification.service.OperationalAlertService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.realtime.RealtimeOperationsService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DistributedGameRoomLockTest {

    @Test
    void acquireSetsRedisLeaseAndReleasesWithOwnerToken() {
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        RealtimeOperationsService operationsService = mock(RealtimeOperationsService.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(
                eq("game:room:lock:las-vegas:10"),
                anyString(),
                eq(Duration.ofSeconds(30))
        )).thenReturn(true);

        DistributedGameRoomLock lock = new DistributedGameRoomLock(redisTemplate, operationsService, null);

        try (DistributedGameRoomLock.LockHandle ignored = lock.acquire("Las Vegas", 10L, Duration.ofSeconds(30))) {
            assertThat(ignored).isNotNull();
        }

        verify(operationsService).recordRoomLockSuccess("las-vegas");
        verify(redisTemplate).execute(
                any(DefaultRedisScript.class),
                eq(List.of("game:room:lock:las-vegas:10")),
                anyString()
        );
    }

    @Test
    void acquireThrowsGameRoomBusyWhenLeaseIsAlreadyHeld() {
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        RealtimeOperationsService operationsService = mock(RealtimeOperationsService.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);

        DistributedGameRoomLock lock = new DistributedGameRoomLock(redisTemplate, operationsService, null);

        assertThatThrownBy(() -> lock.acquire("no-thanks", 10L, Duration.ofSeconds(30)))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.GAME_ROOM_BUSY));
        verify(operationsService).recordRoomLockBusy("no-thanks");
    }

    @Test
    void tryAcquireReturnsEmptyWhenRedisIsUnavailable() {
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        RealtimeOperationsService operationsService = mock(RealtimeOperationsService.class);
        OperationalAlertService alertService = mock(OperationalAlertService.class);
        IllegalStateException failure = new IllegalStateException("redis down");
        when(redisTemplate.opsForValue()).thenThrow(failure);

        DistributedGameRoomLock lock = new DistributedGameRoomLock(redisTemplate, operationsService, alertService);

        Optional<DistributedGameRoomLock.LockHandle> acquired =
                lock.tryAcquire("no-thanks", 10L, Duration.ofSeconds(30));

        assertThat(acquired).isEmpty();
        verify(operationsService).recordRoomLockFailure(eq("no-thanks"), any(IllegalStateException.class));
        verify(alertService).notifyGameRoomLockFailure(eq("no-thanks"), eq("acquire"), any(IllegalStateException.class));
        verify(operationsService, never()).recordRoomLockBusy("no-thanks");
    }
}
