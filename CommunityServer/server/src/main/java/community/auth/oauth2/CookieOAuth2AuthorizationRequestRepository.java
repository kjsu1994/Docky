package community.auth.oauth2;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;
import org.springframework.util.SerializationUtils;
import org.springframework.web.util.WebUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;

@Component
public class CookieOAuth2AuthorizationRequestRepository implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {
    static final String OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME = "oauth2_auth_request";
    static final String OAUTH2_REMEMBER_COOKIE_NAME = "oauth2_remember";
    private static final Duration COOKIE_MAX_AGE = Duration.ofMinutes(5);
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    @Value("${jwt.secret-key:local-development-jwt-secret-change-me-32bytes-minimum}")
    private String signingSecret = "local-development-jwt-secret-change-me-32bytes-minimum";

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME);
        if (cookie == null || cookie.getValue() == null || cookie.getValue().isBlank()) {
            return null;
        }

        try {
            String[] signedPayload = cookie.getValue().split("\\.", -1);
            if (signedPayload.length != 2 || !isSignatureValid(signedPayload[0], signedPayload[1])) {
                return null;
            }

            byte[] decoded = Base64.getUrlDecoder().decode(signedPayload[0]);
            Object value = SerializationUtils.deserialize(decoded);
            return value instanceof OAuth2AuthorizationRequest ? (OAuth2AuthorizationRequest) value : null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    @Override
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest authorizationRequest,
                                         HttpServletRequest request,
                                         HttpServletResponse response) {
        if (authorizationRequest == null) {
            deleteCookie(request, response);
            return;
        }

        byte[] serialized = SerializationUtils.serialize(authorizationRequest);
        String encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(serialized);
        addCookie(request, response, encoded + "." + sign(encoded), COOKIE_MAX_AGE);
        addCookie(request, response, OAUTH2_REMEMBER_COOKIE_NAME, rememberFromRequest(request) ? "true" : "false", COOKIE_MAX_AGE);
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request) {
        return loadAuthorizationRequest(request);
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request,
                                                                 HttpServletResponse response) {
        OAuth2AuthorizationRequest authorizationRequest = loadAuthorizationRequest(request);
        deleteCookie(request, response);
        return authorizationRequest;
    }

    private void deleteCookie(HttpServletRequest request, HttpServletResponse response) {
        addCookie(request, response, "", Duration.ZERO);
        addCookie(request, response, OAUTH2_REMEMBER_COOKIE_NAME, "", Duration.ZERO);
    }

    boolean resolveRemember(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, OAUTH2_REMEMBER_COOKIE_NAME);
        if (cookie == null) {
            return false;
        }
        return "true".equalsIgnoreCase(cookie.getValue());
    }

    private void addCookie(HttpServletRequest request,
                           HttpServletResponse response,
                           String value,
                           Duration maxAge) {
        addCookie(request, response, OAUTH2_AUTHORIZATION_REQUEST_COOKIE_NAME, value, maxAge);
    }

    private void addCookie(HttpServletRequest request,
                           HttpServletResponse response,
                           String name,
                           String value,
                           Duration maxAge) {
        // OAuth2 callbacks are top-level GET redirects, so SameSite=Lax preserves the state cookie.
        ResponseCookie cookie = ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(isSecureRequest(request))
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private boolean rememberFromRequest(HttpServletRequest request) {
        String remember = request.getParameter("remember");
        return "true".equalsIgnoreCase(remember)
                || "1".equals(remember)
                || "yes".equalsIgnoreCase(remember)
                || "on".equalsIgnoreCase(remember);
    }

    private boolean isSecureRequest(HttpServletRequest request) {
        String forwardedProto = request.getHeader("X-Forwarded-Proto");
        return request.isSecure() || (forwardedProto != null && forwardedProto.equalsIgnoreCase("https"));
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException ex) {
            throw new IllegalStateException("OAuth2 authorization cookie signing is not available.", ex);
        }
    }

    private boolean isSignatureValid(String payload, String signature) {
        String expected = sign(payload);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.getBytes(StandardCharsets.UTF_8)
        );
    }
}
