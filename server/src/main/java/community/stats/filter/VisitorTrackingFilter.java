package community.stats.filter;

import community.common.web.ClientIpResolver;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
@Slf4j
public class VisitorTrackingFilter extends OncePerRequestFilter {
    private static final DateTimeFormatter DATE_KEY_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;
    private static final String DAILY_VISITOR_KEY_PREFIX = "stats:visitors:";
    private static final String ANONYMOUS_VISITOR_PREFIX = "ANON:";
    private static final String MEMBER_VISITOR_PREFIX = "MEMBER:";
    private static final long LOCAL_WRITE_SUPPRESSION_MILLIS = 5 * 60 * 1000L;
    private static final long LOCAL_WRITE_CACHE_TRIM_INTERVAL_MILLIS = 60 * 1000L;
    private static final int LOCAL_WRITE_CACHE_MAX_ENTRIES = 20_000;
    private static final String[] NON_VISITOR_PATH_PREFIXES = {
            "/actuator",
            "/swagger-ui",
            "/v3/api-docs",
            "/swagger-resources",
            "/webjars",
            "/assets",
            "/favicon.ico",
            "/banners/events"
    };

    private final RedisTemplate<String, String> redisTemplate;
    private final ClientIpResolver clientIpResolver;
    private final Map<String, Long> recentVisitorWrites = new ConcurrentHashMap<>();
    private volatile long lastRecentVisitorTrimAtMillis;

    public VisitorTrackingFilter(RedisTemplate<String, String> redisTemplate, ClientIpResolver clientIpResolver) {
        this.redisTemplate = redisTemplate;
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();

        return "OPTIONS".equalsIgnoreCase(request.getMethod())
                || "/members/login".equals(uri)
                || "/members/logout".equals(uri)
                || "/error".equals(uri)
                || isNonVisitorPath(uri)
                || isStreamingMediaAssetPath(uri);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String todayKey = DAILY_VISITOR_KEY_PREFIX + LocalDate.now().format(DATE_KEY_FORMAT);
            String visitorId = resolveVisitorId(request);
            trackVisitor(todayKey, visitorId);
        } catch (Throwable e) {
            // Redis dependency/classpath issues must not block user traffic.
            log.warn("Visitor tracking skipped due to Redis error. path={}", request.getRequestURI(), e);
        }

        filterChain.doFilter(request, response);
    }

    private String resolveVisitorId(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated() && StringUtils.hasText(authentication.getName())
                && !"anonymousUser".equals(authentication.getName())) {
            return MEMBER_VISITOR_PREFIX + authentication.getName();
        }

        return ANONYMOUS_VISITOR_PREFIX + clientIpResolver.resolve(request);
    }

    private void trackVisitor(String todayKey, String visitorId) {
        long now = System.currentTimeMillis();
        String cacheKey = todayKey + ":" + visitorId;
        long expiresAt = now + LOCAL_WRITE_SUPPRESSION_MILLIS;
        if (reserveRecentVisitorWrite(cacheKey, now, expiresAt)) {
            trimRecentVisitorWrites(now);
            return;
        }

        try {
            Long added = redisTemplate.opsForSet().add(todayKey, visitorId);
            if (added != null && added > 0L) {
                redisTemplate.expire(todayKey, Duration.ofDays(2));
            }
        } catch (RuntimeException redisError) {
            recentVisitorWrites.remove(cacheKey, expiresAt);
            throw redisError;
        }
        trimRecentVisitorWrites(now);
    }

    private boolean reserveRecentVisitorWrite(String cacheKey, long now, long expiresAt) {
        while (true) {
            Long cachedUntil = recentVisitorWrites.get(cacheKey);
            if (cachedUntil != null && cachedUntil > now) {
                return true;
            }
            // 같은 방문자의 병렬 홈 API 요청은 Redis 호출 전에 로컬 예약을 먼저 잡아 중복 쓰기를 줄인다.
            if (cachedUntil == null) {
                if (recentVisitorWrites.putIfAbsent(cacheKey, expiresAt) == null) {
                    return false;
                }
            } else if (recentVisitorWrites.replace(cacheKey, cachedUntil, expiresAt)) {
                return false;
            }
        }
    }

    private boolean isNonVisitorPath(String uri) {
        if (!StringUtils.hasText(uri)) {
            return false;
        }
        for (String prefix : NON_VISITOR_PATH_PREFIXES) {
            if (uri.equals(prefix) || uri.startsWith(prefix + "/")) {
                return true;
            }
        }
        return false;
    }

    private boolean isStreamingMediaAssetPath(String uri) {
        if (!StringUtils.hasText(uri) || !uri.startsWith("/streaming/videos/")) {
            return false;
        }
        return uri.endsWith("/playlist.m3u8")
                || uri.contains("/hls/")
                || uri.endsWith("/thumbnail");
    }

    private void trimRecentVisitorWrites(long now) {
        boolean overMaxSize = recentVisitorWrites.size() > LOCAL_WRITE_CACHE_MAX_ENTRIES;
        if (!overMaxSize && now - lastRecentVisitorTrimAtMillis < LOCAL_WRITE_CACHE_TRIM_INTERVAL_MILLIS) {
            return;
        }
        lastRecentVisitorTrimAtMillis = now;

        recentVisitorWrites.entrySet().removeIf(entry -> entry.getValue() <= now);
        if (recentVisitorWrites.size() <= LOCAL_WRITE_CACHE_MAX_ENTRIES) {
            return;
        }

        int removed = 0;
        int removeTarget = Math.max(1, LOCAL_WRITE_CACHE_MAX_ENTRIES / 10);
        for (String key : recentVisitorWrites.keySet()) {
            recentVisitorWrites.remove(key);
            removed++;
            if (removed >= removeTarget) {
                break;
            }
        }
    }
}
