package community.auth.filter;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.common.io.BoundedInputStream;
import community.auth.jwt.JwtTokenizer;
import community.auth.login.LoginAttemptRateLimiter;
import community.auth.login.LoginRateLimitExceededException;
import community.auth.refreshtoken.RefreshToken;
import community.auth.refreshtoken.RefreshTokenHasher;
import community.auth.refreshtoken.RefreshTokenRepository;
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

    private final AuthenticationManager authenticationManager;
    private final JwtTokenizer jwtTokenizer;
    private final RedisTemplate<String, String> redisTemplate;
    private final RefreshTokenRepository refreshTokenRepository;
    private final LoginAttemptRateLimiter loginAttemptRateLimiter;

    public JwtAuthenticationFilter(AuthenticationManager authenticationManager,
                                   JwtTokenizer jwtTokenizer,
                                   RedisTemplate<String, String> redisTemplate,
                                   RefreshTokenRepository refreshTokenRepository) {
        this(authenticationManager, jwtTokenizer, redisTemplate, refreshTokenRepository, null);
    }

    public JwtAuthenticationFilter(AuthenticationManager authenticationManager,
                                   JwtTokenizer jwtTokenizer,
                                   RedisTemplate<String, String> redisTemplate,
                                   RefreshTokenRepository refreshTokenRepository,
                                   LoginAttemptRateLimiter loginAttemptRateLimiter) {
        this.authenticationManager = authenticationManager;
        this.jwtTokenizer = jwtTokenizer;
        this.redisTemplate = redisTemplate;
        this.refreshTokenRepository = refreshTokenRepository;
        this.loginAttemptRateLimiter = loginAttemptRateLimiter;
    }

    @Override
    public Authentication attemptAuthentication(HttpServletRequest request, HttpServletResponse response) throws AuthenticationException {
        ObjectMapper objectMapper = new ObjectMapper();
        Map<String, String> loginBody;
        try {
            long contentLength = request.getContentLengthLong();
            if (contentLength > LOGIN_REQUEST_MAX_BYTES) {
                throw new AuthenticationServiceException("Login request body is too large.");
            }
            loginBody = objectMapper.readValue(
                    new BoundedInputStream(request.getInputStream(), LOGIN_REQUEST_MAX_BYTES),
                    new TypeReference<Map<String, String>>() {}
            );
        } catch (IOException ex) {
            throw new AuthenticationServiceException("Invalid login request body.", ex);
        }
        String email = loginBody.getOrDefault("email", "");
        String password = loginBody.getOrDefault("password", "");
        request.setAttribute(LOGIN_EMAIL_ATTRIBUTE, email);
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

        String accessToken = delegateAccessToken(member);
        String refreshToken = delegateRefreshToken(member);

        RefreshToken savedRefreshToken = new RefreshToken();
        savedRefreshToken.setRefreshToken(RefreshTokenHasher.hash(refreshToken));
        refreshTokenRepository.save(savedRefreshToken);

        redisTemplate.opsForValue().set(
                member.getEmail(),
                refreshToken,
                jwtTokenizer.getRefreshTokenExpirationMinutes(),
                TimeUnit.MINUTES
        );

        setTokenResponseHeaders(response);
        response.setHeader("Authorization", "Bearer " + accessToken);
        response.setHeader("Refresh", refreshToken);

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

    private String delegateAccessToken(Member member) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("username", member.getEmail());
        claims.put("roles", member.getRoles());

        String subject = member.getEmail();
        Date tokenExpiration = jwtTokenizer.getTokenExpiration(jwtTokenizer.getAccessTokenExpirationMinutes());
        String base64EncodedSecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());

        return jwtTokenizer.generateAccessToken(claims, subject, tokenExpiration, base64EncodedSecretKey);
    }

    private String delegateRefreshToken(Member member) {
        String subject = member.getEmail();
        Date tokenExpiration = jwtTokenizer.getTokenExpiration(jwtTokenizer.getRefreshTokenExpirationMinutes());
        String base64EncodedSecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());

        String refreshToken = jwtTokenizer.generateRefreshToken(subject, tokenExpiration, base64EncodedSecretKey);

        redisTemplate.opsForValue().set(
                member.getEmail(),
                refreshToken,
                jwtTokenizer.getRefreshTokenExpirationMinutes(),
                TimeUnit.MINUTES
        );

        return refreshToken;
    }
}
