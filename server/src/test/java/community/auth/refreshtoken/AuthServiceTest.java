package community.auth.refreshtoken;

import community.auth.jwt.JwtTokenizer;
import community.auth.oauth2.Oauth2MemberSuccessHandler;
import community.auth.session.AuthSessionService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Date;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private JwtTokenizer jwtTokenizer;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private Oauth2MemberSuccessHandler oauth2MemberSuccessHandler;

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private AuthSessionService authSessionService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(jwtTokenizer, refreshTokenRepository, memberRepository, oauth2MemberSuccessHandler, redisTemplate, authSessionService);
    }

    @Test
    void refreshRejectsBlankTokenBeforeJwtParsing() {
        assertThatThrownBy(() -> authService.refresh(" "))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.REFRESH_TOKEN_NOT_FOUND);

        verify(refreshTokenRepository, never()).findByRefreshToken(anyString());
    }

    @Test
    void refreshRejectsOversizedTokenBeforeJwtParsing() {
        assertThatThrownBy(() -> authService.refresh("a".repeat(4097)))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.NOT_VALIDATE);

        verify(jwtTokenizer, never()).validateToken(anyString());
        verify(refreshTokenRepository, never()).findByRefreshToken(anyString());
    }

    @Test
    void refreshConvertsJwtParserFailuresToStandardUnauthorizedError() {
        when(jwtTokenizer.validateToken("broken-token")).thenThrow(new JwtException("broken"));

        assertThatThrownBy(() -> authService.refresh("broken-token"))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.NOT_VALIDATE);

        verify(refreshTokenRepository, never()).findByRefreshToken(anyString());
    }

    @Test
    void refreshConvertsMalformedJwtPayloadToStandardUnauthorizedError() {
        String token = "header.bm90LWpzb24.signature";
        when(jwtTokenizer.validateToken(token)).thenReturn(true);

        assertThatThrownBy(() -> authService.refresh(token))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.NOT_VALIDATE);

        verify(refreshTokenRepository, never()).findByRefreshToken(anyString());
    }

    @Test
    void refreshRejectsPayloadWithoutSubjectBeforeRepositoryLookup() {
        String token = refreshTokenPayload("{\"exp\":" + Instant.now().plusSeconds(3600).getEpochSecond() + "}");
        when(jwtTokenizer.validateToken(token)).thenReturn(true);

        assertThatThrownBy(() -> authService.refresh(token))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.NOT_VALIDATE);

        verify(refreshTokenRepository, never()).findByRefreshToken(anyString());
    }

    @Test
    void refreshRejectsPayloadWithoutNumericExpiryBeforeRepositoryLookup() {
        String token = refreshTokenPayload("{\"sub\":\"member@example.com\",\"exp\":\"tomorrow\"}");
        when(jwtTokenizer.validateToken(token)).thenReturn(true);

        assertThatThrownBy(() -> authService.refresh(token))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.NOT_VALIDATE);

        verify(refreshTokenRepository, never()).findByRefreshToken(anyString());
    }

    @Test
    void refreshUsesActiveSessionRefreshToken() {
        String token = sessionRefreshToken("member@example.com", "session-1", Instant.now().plusSeconds(7 * 24 * 3600).getEpochSecond());
        RefreshToken stored = new RefreshToken();
        stored.setRefreshToken(RefreshTokenHasher.hash(token));
        Member member = activeMember("member@example.com");
        when(jwtTokenizer.validateToken(token)).thenReturn(true);
        when(authSessionService.findActiveRefreshToken(token)).thenReturn(stored);
        when(memberRepository.findByEmail("member@example.com")).thenReturn(Optional.of(member));
        when(oauth2MemberSuccessHandler.delegateAccessToken(member, "session-1")).thenReturn("access-token");

        Map<String, String> response = authService.refresh(token);

        assertThat(response.get("Authorization")).isEqualTo("Bearer access-token");
        verify(refreshTokenRepository, never()).findByRefreshToken(token);
    }

    @Test
    void refreshMigratesLegacyPlainRefreshTokenToHash() {
        String token = sessionRefreshToken("member@example.com", "session-1", Instant.now().plusSeconds(7 * 24 * 3600).getEpochSecond());
        RefreshToken stored = new RefreshToken();
        stored.setRefreshToken(token);
        Member member = activeMember("member@example.com");
        when(jwtTokenizer.validateToken(token)).thenReturn(true);
        when(authSessionService.findActiveRefreshToken(token)).thenReturn(stored);
        when(memberRepository.findByEmail("member@example.com")).thenReturn(Optional.of(member));
        when(oauth2MemberSuccessHandler.delegateAccessToken(member, "session-1")).thenReturn("access-token");

        authService.refresh(token);

        assertThat(stored.getRefreshToken()).isEqualTo(RefreshTokenHasher.hash(token));
        verify(refreshTokenRepository).save(stored);
    }

    @Test
    void refreshRotatesExpiringSessionRefreshTokenWithSessionPolicy() {
        long expiresSoon = Instant.now().plusSeconds(60).getEpochSecond();
        String token = refreshTokenPayload("{\"sub\":\"member@example.com\",\"typ\":\"refresh\",\"remember\":false,\"sid\":\"session-1\",\"exp\":" + expiresSoon + "}");
        RefreshToken stored = new RefreshToken();
        stored.setRefreshToken(RefreshTokenHasher.hash(token));
        Member member = activeMember("member@example.com");
        when(jwtTokenizer.validateToken(token)).thenReturn(true);
        when(authSessionService.findActiveRefreshToken(token)).thenReturn(stored);
        when(memberRepository.findByEmail("member@example.com")).thenReturn(Optional.of(member));
        when(oauth2MemberSuccessHandler.delegateAccessToken(member, "session-1")).thenReturn("access-token");
        when(jwtTokenizer.getRefreshTokenExpirationMinutes(false)).thenReturn(480);
        when(jwtTokenizer.getTokenExpiration(480)).thenReturn(Date.from(Instant.now().plusSeconds(480 * 60L)));
        when(jwtTokenizer.getSecretKey()).thenReturn("secret");
        when(jwtTokenizer.encodeBase64SecretKey("secret")).thenReturn("encoded-secret");
        when(jwtTokenizer.generateRefreshToken(any(), eq("member@example.com"), any(Date.class), eq("encoded-secret")))
                .thenReturn("rotated-refresh-token");
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        Map<String, String> response = authService.refresh(token);

        assertThat(response.get("Authorization")).isEqualTo("Bearer access-token");
        assertThat(response.get("Refresh")).isEqualTo("rotated-refresh-token");
        verify(authSessionService).markRefreshUsed(
                eq(stored),
                eq(member),
                eq("rotated-refresh-token"),
                eq(false),
                any(LocalDateTime.class),
                isNull(),
                eq("session-1")
        );
        verify(valueOperations).set("member@example.com", "rotated-refresh-token", 480, TimeUnit.MINUTES);
    }

    private String sessionRefreshToken(String email, String sessionId, long expiresAtEpochSeconds) {
        return refreshTokenPayload("{\"sub\":\"" + email + "\",\"typ\":\"refresh\",\"remember\":true,\"sid\":\""
                + sessionId + "\",\"exp\":" + expiresAtEpochSeconds + "}");
    }

    private String refreshToken(String email, long expiresAtEpochSeconds) {
        return refreshTokenPayload("{\"sub\":\"" + email + "\",\"exp\":" + expiresAtEpochSeconds + "}");
    }

    private String refreshTokenPayload(String payloadJson) {
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"HS256\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8));
        return header + "." + payload + ".signature";
    }

    private Member activeMember(String email) {
        Member member = new Member();
        member.setEmail(email);
        member.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
        return member;
    }
}
