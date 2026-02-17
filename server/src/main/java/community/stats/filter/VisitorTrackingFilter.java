package community.stats.filter;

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

        // 프리플라이트/인증 엔드포인트/에러 라우트는 방문자 집계에서 제외
        return "OPTIONS".equalsIgnoreCase(request.getMethod())
                || "/members/login".equals(uri)
                || "/members/logout".equals(uri)
                || "/error".equals(uri);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String todayKey = DAILY_VISITOR_KEY_PREFIX + LocalDate.now().format(DATE_KEY_FORMAT);

        // 로그인 사용자는 사용자 식별자 기반, 익명 사용자는 IP 기반으로 고유 방문 집계
        String visitorId = resolveVisitorId(request);
        redisTemplate.opsForSet().add(todayKey, visitorId);
        redisTemplate.expire(todayKey, Duration.ofDays(2));

        filterChain.doFilter(request, response);
    }

    private String resolveVisitorId(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.isAuthenticated() && StringUtils.hasText(authentication.getName())
                && !"anonymousUser".equals(authentication.getName())) {
            return MEMBER_VISITOR_PREFIX + authentication.getName();
        }

        // 도메인/프록시 배포 환경을 고려해 X-Forwarded-For 헤더를 우선 사용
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
