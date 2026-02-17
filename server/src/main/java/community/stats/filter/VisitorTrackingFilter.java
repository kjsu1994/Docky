package community.stats.filter;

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

@Component
@Slf4j
public class VisitorTrackingFilter extends OncePerRequestFilter {
    private static final DateTimeFormatter DATE_KEY_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;
    private static final String DAILY_VISITOR_KEY_PREFIX = "stats:visitors:";
    private static final String ANONYMOUS_VISITOR_PREFIX = "ANON:";
    private static final String MEMBER_VISITOR_PREFIX = "MEMBER:";

    private final RedisTemplate<String, String> redisTemplate;

    public VisitorTrackingFilter(RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();

        return "OPTIONS".equalsIgnoreCase(request.getMethod())
                || "/members/login".equals(uri)
                || "/members/logout".equals(uri)
                || "/error".equals(uri);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String todayKey = DAILY_VISITOR_KEY_PREFIX + LocalDate.now().format(DATE_KEY_FORMAT);
            String visitorId = resolveVisitorId(request);
            redisTemplate.opsForSet().add(todayKey, visitorId);
            redisTemplate.expire(todayKey, Duration.ofDays(2));
        } catch (Exception e) {
            // Do not block API traffic when visitor tracking storage is unavailable.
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

        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(xForwardedFor)) {
            String clientIp = xForwardedFor.split(",")[0].trim();
            if (StringUtils.hasText(clientIp)) {
                return ANONYMOUS_VISITOR_PREFIX + clientIp;
            }
        }
        return ANONYMOUS_VISITOR_PREFIX + request.getRemoteAddr();
    }
}
