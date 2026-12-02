package community.common.lock;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class DistributedSchedulerLock {
    private static final String LOCK_PREFIX = "scheduler:lock:";
    private static final Duration MIN_LEASE = Duration.ofMillis(100);

    private final RedisTemplate<String, String> redisTemplate;

    public boolean runOncePerLease(String lockName, Duration lease, Runnable task) {
        String key = LOCK_PREFIX + normalizeLockName(lockName);
        String token = UUID.randomUUID().toString();
        try {
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, token, safeLease(lease));
            if (!Boolean.TRUE.equals(acquired)) {
                return false;
            }
        } catch (RuntimeException ex) {
            log.warn("Skipping scheduled job because distributed scheduler lock is unavailable. lockName={}", lockName, ex);
            return false;
        }

        task.run();
        return true;
    }

    private Duration safeLease(Duration lease) {
        if (lease == null || lease.compareTo(MIN_LEASE) < 0) {
            return MIN_LEASE;
        }
        return lease;
    }

    private String normalizeLockName(String lockName) {
        if (!StringUtils.hasText(lockName)) {
            throw new IllegalArgumentException("lockName must not be blank");
        }
        return lockName.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9:_-]", "-");
    }
}
