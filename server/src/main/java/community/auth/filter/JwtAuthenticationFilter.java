package community.auth.filter;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.common.io.BoundedInputStream;
import community.auth.jwt.JwtTokenizer;
import community.auth.login.LoginAttemptRateLimiter;
import community.auth.login.LoginRateLimitExceededException;
import community.auth.refreshtoken.RefreshToken;
import community.auth.refreshtoken.RefreshTokenCookieService;
import community.auth.refreshtoken.RefreshTokenHasher;
import community.auth.refreshtoken.RefreshTokenRepository;
import community.auth.session.AuthSessionService;
import community.member.entity.Member;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class JwtAuthenticationFilter extends UsernamePasswordAuthenticationFilter {
    static final int LOGIN_REQUEST_MAX_BYTES = 4 * 1024;
    public static final String LOGIN_EMAIL_ATTRIBUTE = "community.auth.login.email";
    public static final String LOGIN_REMEMBER_ATTRIBUTE = "community.auth.login.remember";

    private final AuthenticationManager authenticationManager;
    private final JwtTokenizer jwtTokenizer;
    private final RedisTemplate<String, String> redisTemplate;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RefreshTokenCookieService refreshTokenCookieService;
    private final LoginAttemptRateLimiter loginAttemptRateLimiter;
    private final AuthSessionService authSessionService;

    public JwtAuthenticationFilter(AuthenticationManager authenticationManager,
                                   JwtTokenizer jwtTokenizer,
                                   RedisTemplate<String, String> redisTemplate,
                                   RefreshTokenRepository refreshTokenRepository,
                                   RefreshTokenCookieService refreshTokenCookieService) {
        this(authenticationManager, jwtTokenizer, redisTemplate, refreshTokenRepository, refreshTokenCookieService, null, null);
    }

    public JwtAuthenticationFilter(AuthenticationManager authenticationManager,
                                   JwtTokenizer jwtTokenizer,
                                   RedisTemplate<String, String> redisTemplate,
                                   RefreshTokenRepository refreshTokenRepository,
                                   RefreshTokenCookieService refreshTokenCookieService,
                                   LoginAttemptRateLimiter loginAttemptRateLimiter,
                                   AuthSessionService authSessionService) {
        this.authenticationManager = authenticationManager;
        this.jwtTokenizer = jwtTokenizer;
        this.redisTemplate = redisTemplate;
        this.refreshTokenRepository = refreshTokenRepository;
        this.refreshTokenCookieService = refreshTokenCookieService;
        this.loginAttemptRateLimiter = loginAttemptRateLimiter;
        this.authSessionService = authSessionService;
    }

    @Override
    public Authentication attemptAuthentication(HttpServletRequest request, HttpServletResponse response) throws AuthenticationException {
        ObjectMapper objectMapper = new ObjectMapper();
        Map<String, Object> loginBody;
        try {
            long contentLength = request.getContentLengthLong();
            if (contentLength > LOGIN_REQUEST_MAX_BYTES) {
                throw new AuthenticationServiceException("Login request body is too large.");
            }
            loginBody = objectMapper.readValue(
                    new BoundedInputStream(request.getInputStream(), LOGIN_REQUEST_MAX_BYTES),
                    new TypeReference<Map<String, Object>>() {}
            );
        } catch (IOException ex) {
            throw new AuthenticationServiceException("Invalid login request body.", ex);
        }
        String email = stringValue(loginBody.get("email"));
        String password = stringValue(loginBody.get("password"));
        boolean remember = booleanValue(firstPresent(loginBody, "remember", "autoLogin"));
        request.setAttribute(LOGIN_EMAIL_ATTRIBUTE, email);
        request.setAttribute(LOGIN_REMEMBER_ATTRIBUTE, remember);
        if (loginAttemptRateLimiter != null) {
            loginAttemptRateLimiter.assertAllowed(email, request);
        }

        UsernamePasswordAuthenticationToken authenticationToken =
                new UsernamePasswordAuthenticationToken(email, password);

        return authenticationManager.authenticate(authenticationToken);
    }

    @Override
    protected void successfulAuthentication(HttpServletRequest request,
                                            HttpServletResponse response,
                                            FilterChain chain,
                                            Authentication authResult) throws IOException, ServletException {
        Member member = (Member) authResult.getPrincipal();
        if (loginAttemptRateLimiter != null) {
            loginAttemptRateLimiter.recordSuccess(member.getEmail(), request);
        }

        boolean remember = Boolean.TRUE.equals(request.getAttribute(LOGIN_REMEMBER_ATTRIBUTE));
        String sessionId = authSessionService == null ? java.util.UUID.randomUUID().toString().replace("-", "") : authSessionService.newSessionId();
        String accessToken = delegateAccessToken(member, sessionId);
        String refreshToken = delegateRefreshToken(member, remember, sessionId);
        int refreshExpirationMinutes = jwtTokenizer.getRefreshTokenExpirationMinutes(remember);

        if (authSessionService != null) {
            authSessionService.createSession(member, refreshToken, remember, refreshExpirationMinutes, request, sessionId);
        } else {
            RefreshToken savedRefreshToken = new RefreshToken();
            savedRefreshToken.setRefreshToken(RefreshTokenHasher.hash(refreshToken));
            refreshTokenRepository.save(savedRefreshToken);
        }

        redisTemplate.opsForValue().set(
                member.getEmail(),
                refreshToken,
                refreshExpirationMinutes,
                TimeUnit.MINUTES
        );

        setTokenResponseHeaders(response);
        response.setHeader("Authorization", "Bearer " + accessToken);
        refreshTokenCookieService.addRefreshTokenCookie(request, response, refreshToken, TimeUnit.MINUTES.toSeconds(refreshExpirationMinutes));

        this.getSuccessHandler().onAuthenticationSuccess(request, response, authResult);
    }

    @Override
    protected void unsuccessfulAuthentication(HttpServletRequest request,
                                              HttpServletResponse response,
                                              AuthenticationException failed) throws IOException, ServletException {
        if (loginAttemptRateLimiter != null && !(failed instanceof LoginRateLimitExceededException)) {
            Object email = request.getAttribute(LOGIN_EMAIL_ATTRIBUTE);
            loginAttemptRateLimiter.recordFailure(email instanceof String ? (String) email : null, request);
        }
        super.unsuccessfulAuthentication(request, response, failed);
    }

    private void setTokenResponseHeaders(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Pragma", "no-cache");
    }

    private String delegateAccessToken(Member member, String sessionId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("username", member.getEmail());
        claims.put("roles", member.getRoles());
        claims.put(AuthSessionService.SESSION_ID_CLAIM, sessionId);

        String subject = member.getEmail();
        Date tokenExpiration = jwtTokenizer.getTokenExpiration(jwtTokenizer.getAccessTokenExpirationMinutes());
        String base64EncodedSecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());

        return jwtTokenizer.generateAccessToken(claims, subject, tokenExpiration, base64EncodedSecretKey);
    }

    private String delegateRefreshToken(Member member, boolean remember, String sessionId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("typ", "refresh");
        claims.put("remember", remember);
        claims.put(AuthSessionService.SESSION_ID_CLAIM, sessionId);

        String subject = member.getEmail();
        int expirationMinutes = jwtTokenizer.getRefreshTokenExpirationMinutes(remember);
        Date tokenExpiration = jwtTokenizer.getTokenExpiration(expirationMinutes);
        String base64EncodedSecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());

        return jwtTokenizer.generateRefreshToken(claims, subject, tokenExpiration, base64EncodedSecretKey);
    }

    private Object firstPresent(Map<String, Object> source, String... keys) {
        for (String key : keys) {
            if (source.containsKey(key)) {
                return source.get(key);
            }
        }
        return null;
    }

    private String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private boolean booleanValue(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        if (value instanceof String) {
            String normalized = ((String) value).trim();
            return "true".equalsIgnoreCase(normalized)
                    || "1".equals(normalized)
                    || "yes".equalsIgnoreCase(normalized)
                    || "on".equalsIgnoreCase(normalized);
        }
        return false;
    }
}
