package community.auth.handler;

import community.auth.jwt.JwtTokenizer;
import community.auth.refreshtoken.RefreshTokenCookieService;
import community.auth.session.AuthSessionService;
import io.jsonwebtoken.Claims;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutHandler;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Date;
import java.util.concurrent.TimeUnit;

public class MemberLogoutHandler implements LogoutHandler {
    private final JwtTokenizer jwtTokenizer;

    private final RedisTemplate<String, String> redisTemplate;

    private final RefreshTokenCookieService refreshTokenCookieService;
    private final AuthSessionService authSessionService;

    public MemberLogoutHandler(JwtTokenizer jwtTokenizer,
                               RedisTemplate<String, String> redisTemplate,
                               RefreshTokenCookieService refreshTokenCookieService,
                               AuthSessionService authSessionService) {
        this.jwtTokenizer = jwtTokenizer;
        this.redisTemplate = redisTemplate;
        this.refreshTokenCookieService = refreshTokenCookieService;
        this.authSessionService = authSessionService;
    }

    @Override
    public void logout(HttpServletRequest request,
                       HttpServletResponse response,
                       Authentication authentication) {

        String accessToken = getAccessToken(request);
        Claims claims = verifyJws(accessToken);

        String email = (String) claims.get("username");

        long remainExpTime = calculateRemainExpiration(claims);

        if (redisTemplate.opsForValue().get(email) != null) {
            redisTemplate.delete(email);
            redisTemplate.opsForValue().set(
                    accessToken,
                    "logout",
                    remainExpTime,
                    TimeUnit.MILLISECONDS);
        }
        authSessionService.revokeCurrentSession(request);
        refreshTokenCookieService.clearRefreshTokenCookie(request, response);
    }

    private String getAccessToken(HttpServletRequest request) {
        String bearerToken = request.getHeader("Authorization");
        if (StringUtils.hasText(bearerToken)
                && bearerToken.regionMatches(true, 0, "Bearer ", 0, "Bearer ".length())) {
            return bearerToken.substring("Bearer ".length()).trim();
        }

        return null;
    }

    private Claims verifyJws(String accessToken) {
        String encodeBase64SecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());
        return jwtTokenizer.getClaims(accessToken, encodeBase64SecretKey).getBody();
    }

    private long calculateRemainExpiration(Claims claims) {
        return claims.getExpiration().getTime() - new Date().getTime();
    }
}
