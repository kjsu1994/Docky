package community.auth.login;

import community.common.web.ClientIpResolver;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class LoginAttemptRateLimiter {
    private static final int EMAIL_IP_FAILURE_LIMIT = 8;
    private static final int EMAIL_FAILURE_LIMIT = 24;
    private static final int IP_FAILURE_LIMIT = 80;
    private static final long WINDOW_MILLIS = 10 * 60 * 1000L;
    private static final long BLOCK_MILLIS = 5 * 60 * 1000L;
    private static final int MAX_TRACKED_KEYS = 20_000;

    private final ClientIpResolver clientIpResolver;
    private final Clock clock;
    private final ConcurrentMap<String, AttemptBucket> attempts = new ConcurrentHashMap<>();

    @Autowired
    public LoginAttemptRateLimiter(ClientIpResolver clientIpResolver) {
        this(clientIpResolver, Clock.systemUTC());
    }

    LoginAttemptRateLimiter(ClientIpResolver clientIpResolver, Clock clock) {
        this.clientIpResolver = Objects.requireNonNull(clientIpResolver, "clientIpResolver");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public void assertAllowed(String email, HttpServletRequest request) {
        long now = nowMillis();
        trimExpiredBuckets(now);
        for (RateKey rateKey : rateKeys(email, request)) {
            AttemptBucket bucket = attempts.get(rateKey.key);
            if (bucket != null && bucket.blockedUntilMillis > now) {
                throw new LoginRateLimitExceededException("Too many failed login attempts.");
            }
        }
    }

    public void recordFailure(String email, HttpServletRequest request) {
        long now = nowMillis();
        trimExpiredBuckets(now);
        for (RateKey rateKey : rateKeys(email, request)) {
            attempts.compute(rateKey.key, (key, bucket) -> incrementFailure(bucket, rateKey.limit, now));
        }
        if (attempts.size() > MAX_TRACKED_KEYS) {
            attempts.clear();
        }
    }

    public void recordSuccess(String email, HttpServletRequest request) {
        for (RateKey rateKey : rateKeys(email, request)) {
            if (!rateKey.ipOnly) {
                attempts.remove(rateKey.key);
            }
        }
    }

    private AttemptBucket incrementFailure(AttemptBucket bucket, int limit, long now) {
        if (bucket == null || bucket.windowExpiresAtMillis <= now) {
            bucket = new AttemptBucket(now + WINDOW_MILLIS, 0, 0);
        }
        int failures = bucket.failures + 1;
        long blockedUntil = failures >= limit
                ? Math.max(bucket.blockedUntilMillis, now + BLOCK_MILLIS)
                : bucket.blockedUntilMillis;
        return new AttemptBucket(bucket.windowExpiresAtMillis, failures, blockedUntil);
    }

    private List<RateKey> rateKeys(String email, HttpServletRequest request) {
        String normalizedEmail = normalizeEmail(email);
        String ip = clientIpResolver.resolve(request);
        List<RateKey> keys = new ArrayList<>(3);
        keys.add(new RateKey("ip:" + ip, IP_FAILURE_LIMIT, true));
        if (StringUtils.hasText(normalizedEmail)) {
            keys.add(new RateKey("email:" + normalizedEmail, EMAIL_FAILURE_LIMIT, false));
            keys.add(new RateKey("email-ip:" + normalizedEmail + ":" + ip, EMAIL_IP_FAILURE_LIMIT, false));
        }
        return keys;
    }

    private String normalizeEmail(String email) {
        if (!StringUtils.hasText(email)) {
            return null;
        }
        String trimmed = email.trim();
        if (trimmed.length() > 254) {
            trimmed = trimmed.substring(0, 254);
        }
        return trimmed.toLowerCase(Locale.ROOT);
    }

    private void trimExpiredBuckets(long now) {
        if (attempts.isEmpty()) {
            return;
        }
        attempts.entrySet().removeIf(entry -> {
            AttemptBucket bucket = entry.getValue();
            return bucket.windowExpiresAtMillis <= now && bucket.blockedUntilMillis <= now;
        });
    }

    private long nowMillis() {
        return clock.millis();
    }

    private static final class RateKey {
        private final String key;
        private final int limit;
        private final boolean ipOnly;

        private RateKey(String key, int limit, boolean ipOnly) {
            this.key = key;
            this.limit = limit;
            this.ipOnly = ipOnly;
        }
    }

    private static final class AttemptBucket {
        private final long windowExpiresAtMillis;
        private final int failures;
        private final long blockedUntilMillis;

        private AttemptBucket(long windowExpiresAtMillis, int failures, long blockedUntilMillis) {
            this.windowExpiresAtMillis = windowExpiresAtMillis;
            this.failures = failures;
            this.blockedUntilMillis = blockedUntilMillis;
        }
    }
}
