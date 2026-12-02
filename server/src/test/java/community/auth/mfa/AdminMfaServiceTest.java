package community.auth.mfa;

import community.auth.session.AuthSessionService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletRequest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminMfaServiceTest {

    @Test
    void nonAdminStatusDoesNotRequireMfa() {
        Fixture fixture = fixture();
        Member member = member("user@example.com", "ROLE_USER");

        AdminMfaDto.StatusResponse response = fixture.service.status(member, request());

        assertThat(response.isRequired()).isFalse();
        assertThat(response.isVerified()).isTrue();
    }

    @Test
    void sendCreatesChallengeAndSendsEmail() {
        Fixture fixture = fixture();
        Member admin = member("admin@example.com", "ROLE_ADMIN");
        MockHttpServletRequest request = request();
        when(fixture.redisTemplate.hasKey("admin:mfa:send-limit:sid:session-1")).thenReturn(false);

        AdminMfaDto.SendResponse response = fixture.service.send(admin, request);

        assertThat(response.isSent()).isTrue();
        assertThat(response.getExpiresInSeconds()).isEqualTo(300);
        verify(fixture.valueOperations).set(eq("admin:mfa:challenge:sid:session-1"), anyString(), eq(300L), eq(TimeUnit.SECONDS));
        verify(fixture.valueOperations).set("admin:mfa:send-limit:sid:session-1", "1", 60L, TimeUnit.SECONDS);
        verify(fixture.mailSender).send(any(SimpleMailMessage.class));
    }

    @Test
    void confirmStoresVerifiedSession() {
        Fixture fixture = fixture();
        Member admin = member("admin@example.com", "ROLE_ADMIN");
        MockHttpServletRequest request = request();
        when(fixture.valueOperations.get("admin:mfa:challenge:sid:session-1")).thenReturn(sha256("123456"));

        AdminMfaDto.ConfirmResponse response = fixture.service.confirm(admin, request, "123456");

        assertThat(response.isVerified()).isTrue();
        assertThat(response.getTtlSeconds()).isEqualTo(43200);
        verify(fixture.redisTemplate).delete("admin:mfa:challenge:sid:session-1");
        verify(fixture.valueOperations).set("admin:mfa:verified:sid:session-1", "1", 43200L, TimeUnit.SECONDS);
    }

    @Test
    void confirmRejectsWrongCode() {
        Fixture fixture = fixture();
        Member admin = member("admin@example.com", "ROLE_ADMIN");
        when(fixture.valueOperations.get("admin:mfa:challenge:sid:session-1")).thenReturn(sha256("123456"));

        assertThatThrownBy(() -> fixture.service.confirm(admin, request(), "000000"))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.ADMIN_MFA_CODE_INVALID));
    }

    private Fixture fixture() {
        @SuppressWarnings("unchecked")
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        JavaMailSender mailSender = mock(JavaMailSender.class);
        return new Fixture(new AdminMfaService(redisTemplate, mailSender), redisTemplate, valueOperations, mailSender);
    }

    private MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(AuthSessionService.SESSION_ID_REQUEST_ATTRIBUTE, "session-1");
        return request;
    }

    private Member member(String email, String role) {
        Member member = new Member();
        member.setEmail(email);
        member.setRoles(List.of(role));
        return member;
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(value.toLowerCase().getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hashed.length * 2);
            for (byte item : hashed) {
                builder.append(String.format("%02x", item));
            }
            return builder.toString();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static class Fixture {
        private final AdminMfaService service;
        private final RedisTemplate<String, String> redisTemplate;
        private final ValueOperations<String, String> valueOperations;
        private final JavaMailSender mailSender;

        private Fixture(AdminMfaService service,
                        RedisTemplate<String, String> redisTemplate,
                        ValueOperations<String, String> valueOperations,
                        JavaMailSender mailSender) {
            this.service = service;
            this.redisTemplate = redisTemplate;
            this.valueOperations = valueOperations;
            this.mailSender = mailSender;
        }
    }
}
