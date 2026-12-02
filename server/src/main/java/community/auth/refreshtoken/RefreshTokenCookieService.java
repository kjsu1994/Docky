package community.auth.refreshtoken;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.util.WebUtils;

import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.Optional;

@Component
public class RefreshTokenCookieService {
    public static final String REFRESH_TOKEN_COOKIE_NAME = "docky_refresh";
    public static final String REFRESH_HINT_COOKIE_NAME = "docky_refresh_hint";
    private static final int MAX_REFRESH_TOKEN_LENGTH = 4096;
    private static final String[] REFRESH_TOKEN_COOKIE_PATHS = {"/api/auth", "/auth"};
    private static final String HINT_COOKIE_PATH = "/";

    public Optional<String> resolveRefreshToken(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, REFRESH_TOKEN_COOKIE_NAME);
        if (cookie == null || !StringUtils.hasText(cookie.getValue())) {
            return Optional.empty();
        }
        String value = cookie.getValue().trim();
        if (value.length() > MAX_REFRESH_TOKEN_LENGTH) {
            return Optional.empty();
        }
        return Optional.of(value);
    }

    public boolean hasRefreshTokenCookie(HttpServletRequest request) {
        return resolveRefreshToken(request).isPresent();
    }

    public void addRefreshTokenCookie(HttpServletRequest request,
                                      HttpServletResponse response,
                                      String refreshToken,
                                      long maxAgeSeconds) {
        if (!StringUtils.hasText(refreshToken) || maxAgeSeconds <= 0) {
            clearRefreshTokenCookie(request, response);
            return;
        }
        Duration maxAge = Duration.ofSeconds(maxAgeSeconds);
        for (String path : REFRESH_TOKEN_COOKIE_PATHS) {
            response.addHeader(HttpHeaders.SET_COOKIE, buildCookie(request, REFRESH_TOKEN_COOKIE_NAME, refreshToken, path, maxAge, true));
        }
        response.addHeader(HttpHeaders.SET_COOKIE, buildCookie(request, REFRESH_HINT_COOKIE_NAME, "1", HINT_COOKIE_PATH, maxAge, false));
    }

    public void clearRefreshTokenCookie(HttpServletRequest request, HttpServletResponse response) {
        for (String path : REFRESH_TOKEN_COOKIE_PATHS) {
            response.addHeader(HttpHeaders.SET_COOKIE, buildCookie(request, REFRESH_TOKEN_COOKIE_NAME, "", path, Duration.ZERO, true));
        }
        response.addHeader(HttpHeaders.SET_COOKIE, buildCookie(request, REFRESH_HINT_COOKIE_NAME, "", HINT_COOKIE_PATH, Duration.ZERO, false));
    }

    private String buildCookie(HttpServletRequest request,
                               String name,
                               String value,
                               String path,
                               Duration maxAge,
                               boolean httpOnly) {
        return ResponseCookie.from(name, value)
                .httpOnly(httpOnly)
                .secure(isSecureRequest(request))
                .sameSite("Lax")
                .path(path)
                .maxAge(maxAge)
                .build()
                .toString();
    }

    private boolean isSecureRequest(HttpServletRequest request) {
        String forwardedProto = request.getHeader("X-Forwarded-Proto");
        return request.isSecure() || (forwardedProto != null && forwardedProto.equalsIgnoreCase("https"));
    }
}
