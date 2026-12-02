package community.common.lock;

import community.admin.notification.service.OperationalAlertService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.realtime.RealtimeOperationsService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Component
public class DistributedGameRoomLock {
    private static final String LOCK_PREFIX = "game:room:lock:";
    private static final Duration MIN_LEASE = Duration.ofMillis(100);
    private static final String RELEASE_SCRIPT =
            "if redis.call('get', KEYS[1]) == ARGV[1] then " +
                    "return redis.call('del', KEYS[1]) " +
                    "else return 0 end";
    private static final DefaultRedisScript<Long> RELEASE_REDIS_SCRIPT =
            new DefaultRedisScript<>(RELEASE_SCRIPT, Long.class);

    private final RedisTemplate<String, String> redisTemplate;
    private final RealtimeOperationsService realtimeOperationsService;
    private final OperationalAlertService operationalAlertService;

    public DistributedGameRoomLock(RedisTemplate<String, String> redisTemplate) {
        this(redisTemplate, null, null);
    }

    @Autowired
    public DistributedGameRoomLock(RedisTemplate<String, String> redisTemplate,
                                   RealtimeOperationsService realtimeOperationsService,
                                   OperationalAlertService operationalAlertService) {
        this.redisTemplate = redisTemplate;
        this.realtimeOperationsService = realtimeOperationsService;
        this.operationalAlertService = operationalAlertService;
    }

    public LockHandle acquire(String gameCode, Long roomId, Duration lease) {
        return tryAcquire(gameCode, roomId, lease)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.GAME_ROOM_BUSY));
    }

    public Optional<LockHandle> tryAcquire(String gameCode, Long roomId, Duration lease) {
        String normalizedGameCode = normalize(gameCode);
        String key = lockKey(normalizedGameCode, roomId);
        if (redisTemplate == null) {
            return Optional.of(new LockHandle(this, key, normalizedGameCode, "local-test", true));
        }
        String token = UUID.randomUUID().toString();
        try {
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, token, safeLease(lease));
            if (!Boolean.TRUE.equals(acquired)) {
                recordBusy(normalizedGameCode);
                return Optional.empty();
            }
            recordSuccess(normalizedGameCode);
            return Optional.of(new LockHandle(this, key, normalizedGameCode, token, false));
        } catch (RuntimeException ex) {
            log.warn("Game room distributed lock is unavailable. key={}, errorType={}",
                    key,
                    ex.getClass().getSimpleName());
            recordFailure(normalizedGameCode, "acquire", ex);
            return Optional.empty();
        }
    }

    private Duration safeLease(Duration lease) {
        if (lease == null || lease.compareTo(MIN_LEASE) < 0) {
            return MIN_LEASE;
        }
        return lease;
    }

    private String lockKey(String normalizedGameCode, Long roomId) {
        if (!StringUtils.hasText(normalizedGameCode) || roomId == null || roomId <= 0) {
            throw new IllegalArgumentException("gameCode and roomId are required");
        }
        return LOCK_PREFIX + normalizedGameCode + ":" + roomId;
    }

    private String normalize(String gameCode) {
        if (!StringUtils.hasText(gameCode)) {
            return "";
        }
        return gameCode.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9:_-]", "-");
    }

    private void close(LockHandle handle) {
        if (handle.localOnly) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    releaseNow(handle);
                }
            });
            return;
        }
        releaseNow(handle);
    }

    private void releaseNow(LockHandle handle) {
        try {
            redisTemplate.execute(RELEASE_REDIS_SCRIPT, List.of(handle.key), handle.token);
        } catch (RuntimeException ex) {
            log.warn("Game room distributed lock release failed. key={}, errorType={}",
                    handle.key,
                    ex.getClass().getSimpleName());
            recordFailure(handle.gameCode, "release", ex);
        }
    }

    private void recordSuccess(String gameCode) {
        if (realtimeOperationsService != null) {
            realtimeOperationsService.recordRoomLockSuccess(gameCode);
        }
    }

    private void recordBusy(String gameCode) {
        if (realtimeOperationsService != null) {
            realtimeOperationsService.recordRoomLockBusy(gameCode);
        }
    }

    private void recordFailure(String gameCode, String stage, RuntimeException exception) {
        if (realtimeOperationsService != null) {
            realtimeOperationsService.recordRoomLockFailure(gameCode, exception);
        }
        if (operationalAlertService != null) {
            operationalAlertService.notifyGameRoomLockFailure(gameCode, stage, exception);
        }
    }

    public static final class LockHandle implements AutoCloseable {
        private final DistributedGameRoomLock owner;
        private final String key;
        private final String gameCode;
        private final String token;
        private final boolean localOnly;
        private final AtomicBoolean closed = new AtomicBoolean(false);

        private LockHandle(DistributedGameRoomLock owner, String key, String gameCode, String token, boolean localOnly) {
            this.owner = owner;
            this.key = key;
            this.gameCode = gameCode;
            this.token = token;
            this.localOnly = localOnly;
        }

        @Override
        public void close() {
            if (closed.compareAndSet(false, true)) {
                owner.close(this);
            }
        }
    }
}
