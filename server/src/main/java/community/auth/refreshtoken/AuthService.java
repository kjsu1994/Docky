package community.auth.refreshtoken;

import community.auth.jwt.JwtTokenizer;
import community.auth.oauth2.Oauth2MemberSuccessHandler;
import community.auth.session.AuthSessionService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.json.BasicJsonParser;
import org.springframework.boot.json.JsonParser;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.servlet.http.HttpServletRequest;

@Service
@RequiredArgsConstructor
public class AuthService {
    private static final int MAX_REFRESH_TOKEN_LENGTH = 4096;
    public static final String REFRESH_COOKIE_MAX_AGE_SECONDS = "Refresh-Cookie-Max-Age-Seconds";

    private final JwtTokenizer jwtTokenizer;
    private final RefreshTokenRepository refreshTokenRepository;
    private final MemberRepository memberRepository;
    private final Oauth2MemberSuccessHandler oauth2MemberSuccessHandler;
    private final RedisTemplate<String, String> redisTemplate;
    private final AuthSessionService authSessionService;

    public Map<String, String> refresh(String refreshToken) {
        return refresh(refreshToken, null);
    }

    public Map<String, String> refresh(String refreshToken, HttpServletRequest request) {
        if (!StringUtils.hasText(refreshToken)) {
            throw new BusinessLogicException(ExceptionCode.REFRESH_TOKEN_NOT_FOUND);
        }
        if (refreshToken.length() > MAX_REFRESH_TOKEN_LENGTH) {
            throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
        }

        try {
            if (!jwtTokenizer.validateToken(refreshToken)) {
                throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
            }
        } catch (JwtException | IllegalArgumentException e) {
            throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
        }

        Map<String, Object> payload = parseRefreshPayload(refreshToken);
        String email = payload.get("sub") instanceof String ? (String) payload.get("sub") : null;
        Object expValue = payload.get("exp");
        Object tokenType = payload.get("typ");
        if (!StringUtils.hasText(email) || !(expValue instanceof Number)) {
            throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
        }
        if (tokenType != null && !"refresh".equals(tokenType)) {
            throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
        }

        RefreshToken storedRefreshToken = authSessionService.findActiveRefreshToken(refreshToken);
        Member member = memberRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));
        if (member.getMemberStatus() == Member.MemberStatus.MEMBER_QUIT) {
            throw new BusinessLogicException(ExceptionCode.ACCOUNT_DISABLED);
        }
        if (isIssuedBeforeInvalidation(payload.get("iat"), member.getCredentialsInvalidatedAt())) {
            throw new BusinessLogicException(ExceptionCode.CREDENTIALS_EXPIRED);
        }

        long now = System.currentTimeMillis();
        long refreshExpireTime = ((Number) expValue).longValue() * 1000;
        boolean remember = parseRemember(payload.get("remember"));
        int refreshExpirationMinutes = jwtTokenizer.getRefreshTokenExpirationMinutes(remember);
        String sessionId = resolveSessionId(payload, storedRefreshToken);
        String accessToken = oauth2MemberSuccessHandler.delegateAccessToken(member, sessionId);
        Map<String, String> response = new HashMap<>();

        if (shouldRotateRefreshToken(refreshExpireTime, now, refreshExpirationMinutes) || !payload.containsKey(AuthSessionService.SESSION_ID_CLAIM)) {
            String rotatedRefreshToken = createRefreshToken(member, remember, refreshExpirationMinutes, sessionId);
            response.put("Refresh", rotatedRefreshToken);
            response.put(REFRESH_COOKIE_MAX_AGE_SECONDS, String.valueOf(TimeUnit.MINUTES.toSeconds(refreshExpirationMinutes)));
            authSessionService.markRefreshUsed(
                    storedRefreshToken,
                    member,
                    rotatedRefreshToken,
                    remember,
                    LocalDateTime.now().plusMinutes(refreshExpirationMinutes),
                    request,
                    sessionId
            );
            redisTemplate.opsForValue().set(member.getEmail(), rotatedRefreshToken, refreshExpirationMinutes, TimeUnit.MINUTES);
        } else {
            migratePlainRefreshTokenIfNeeded(storedRefreshToken, refreshToken);
            authSessionService.markRefreshUsed(
                    storedRefreshToken,
                    member,
                    refreshToken,
                    remember,
                    Instant.ofEpochMilli(refreshExpireTime).atZone(ZoneId.systemDefault()).toLocalDateTime(),
                    request,
                    sessionId
            );
            long remainingSeconds = Math.max(1L, TimeUnit.MILLISECONDS.toSeconds(refreshExpireTime - now));
            response.put(REFRESH_COOKIE_MAX_AGE_SECONDS, String.valueOf(remainingSeconds));
        }
        response.put("Authorization", "Bearer " + accessToken);
        return response;
    }

    private Map<String, Object> parseRefreshPayload(String refreshToken) {
        String[] tokenParts = refreshToken.split("\\.");
        if (tokenParts.length < 2) {
            throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
        }

        try {
            String payloadJwt = tokenParts[1];
            String json = new String(Base64.getUrlDecoder().decode(payloadJwt), StandardCharsets.UTF_8);
            JsonParser jsonParser = new BasicJsonParser();
            return jsonParser.parseMap(json);
        } catch (IllegalArgumentException e) {
            throw new BusinessLogicException(ExceptionCode.NOT_VALIDATE);
        }
    }

    private void migratePlainRefreshTokenIfNeeded(RefreshToken storedRefreshToken, String refreshToken) {
        String hashedRefreshToken = RefreshTokenHasher.hash(refreshToken);
        if (!hashedRefreshToken.equals(storedRefreshToken.getRefreshToken())) {
            storedRefreshToken.setRefreshToken(hashedRefreshToken);
            refreshTokenRepository.save(storedRefreshToken);
        }
    }

    private boolean parseRemember(Object rememberValue) {
        if (rememberValue == null) {
            return true;
        }
        if (rememberValue instanceof Boolean) {
            return (Boolean) rememberValue;
        }
        if (rememberValue instanceof String) {
            return "true".equalsIgnoreCase(((String) rememberValue).trim());
        }
        return false;
    }

    private boolean shouldRotateRefreshToken(long refreshExpireTimeMillis, long nowMillis, int refreshExpirationMinutes) {
        if (refreshExpirationMinutes <= 0) {
            return false;
        }
        long remainingMillis = refreshExpireTimeMillis - nowMillis;
        long totalMillis = TimeUnit.MINUTES.toMillis(refreshExpirationMinutes);
        long thresholdMillis = Math.min(TimeUnit.HOURS.toMillis(24), Math.max(TimeUnit.MINUTES.toMillis(5), totalMillis / 4));
        return remainingMillis <= thresholdMillis;
    }

    private boolean isIssuedBeforeInvalidation(Object issuedAtValue, LocalDateTime invalidatedAt) {
        if (!(issuedAtValue instanceof Number) || invalidatedAt == null) {
            return false;
        }
        Instant issuedAt = Instant.ofEpochSecond(((Number) issuedAtValue).longValue());
        Instant invalidated = invalidatedAt.atZone(ZoneId.systemDefault()).toInstant();
        return issuedAt.isBefore(invalidated);
    }

    private String resolveSessionId(Map<String, Object> payload, RefreshToken storedRefreshToken) {
        Object sessionIdClaim = payload.get(AuthSessionService.SESSION_ID_CLAIM);
        if (sessionIdClaim instanceof String && StringUtils.hasText((String) sessionIdClaim)) {
            return (String) sessionIdClaim;
        }
        if (StringUtils.hasText(storedRefreshToken.getSessionId())) {
            return storedRefreshToken.getSessionId();
        }
        return authSessionService.newSessionId();
    }

    private String createRefreshToken(Member member, boolean remember, int refreshExpirationMinutes, String sessionId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("typ", "refresh");
        claims.put("remember", remember);
        claims.put(AuthSessionService.SESSION_ID_CLAIM, sessionId);

        Date expiration = jwtTokenizer.getTokenExpiration(refreshExpirationMinutes);
        String base64EncodedSecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());
        return jwtTokenizer.generateRefreshToken(claims, member.getEmail(), expiration, base64EncodedSecretKey);
    }
}
