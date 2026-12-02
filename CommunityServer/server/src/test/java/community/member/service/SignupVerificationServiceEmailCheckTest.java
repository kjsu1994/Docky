package community.member.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.repository.MemberRepository;
import community.member.repository.SignupVerificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SignupVerificationServiceEmailCheckTest {

    @Test
    void emailAvailabilityCheckIncrementsSeparateRedisWindows() {
        Fixture fixture = fixture();
        when(fixture.valueOperations.get("signup:email-check:email-hourly:new@example.com")).thenReturn(null);
        when(fixture.valueOperations.get("signup:email-check:ip-hourly:203.0.113.21")).thenReturn(null);
        when(fixture.valueOperations.increment("signup:email-check:email-hourly:new@example.com")).thenReturn(1L);
        when(fixture.valueOperations.increment("signup:email-check:ip-hourly:203.0.113.21")).thenReturn(1L);

        fixture.service.recordEmailAvailabilityCheck(" New@Example.com ", "203.0.113.21");

        verify(fixture.valueOperations).increment("signup:email-check:email-hourly:new@example.com");
        verify(fixture.valueOperations).increment("signup:email-check:ip-hourly:203.0.113.21");
        verify(fixture.redisTemplate).expire("signup:email-check:email-hourly:new@example.com", Duration.ofHours(1));
        verify(fixture.redisTemplate).expire("signup:email-check:ip-hourly:203.0.113.21", Duration.ofHours(1));
    }

    @Test
    void emailAvailabilityCheckRejectsWhenIpWindowIsExhaustedBeforeIncrement() {
        Fixture fixture = fixture();
        when(fixture.valueOperations.get("signup:email-check:email-hourly:scan@example.com")).thenReturn("0");
        when(fixture.valueOperations.get("signup:email-check:ip-hourly:203.0.113.21")).thenReturn("120");

        assertThatThrownBy(() -> fixture.service.recordEmailAvailabilityCheck("scan@example.com", "203.0.113.21"))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode())
                                .isEqualTo(ExceptionCode.EMAIL_VERIFICATION_REQUEST_RATE_LIMITED));

        verify(fixture.valueOperations, never()).increment("signup:email-check:email-hourly:scan@example.com");
        verify(fixture.valueOperations, never()).increment("signup:email-check:ip-hourly:203.0.113.21");
    }

    private Fixture fixture() {
        @SuppressWarnings("unchecked")
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        SignupVerificationService service = new SignupVerificationService(
                mock(SignupVerificationRepository.class),
                mock(MemberRepository.class),
                mock(PasswordEncoder.class),
                mock(JavaMailSender.class),
                redisTemplate
        );
        ReflectionTestUtils.setField(service, "maxEmailChecksPerEmailPerHour", 30L);
        ReflectionTestUtils.setField(service, "maxEmailChecksPerIpPerHour", 120L);
        return new Fixture(service, redisTemplate, valueOperations);
    }

    private static class Fixture {
        private final SignupVerificationService service;
        private final RedisTemplate<String, String> redisTemplate;
        private final ValueOperations<String, String> valueOperations;

        private Fixture(SignupVerificationService service,
                        RedisTemplate<String, String> redisTemplate,
                        ValueOperations<String, String> valueOperations) {
            this.service = service;
            this.redisTemplate = redisTemplate;
            this.valueOperations = valueOperations;
        }
    }
}
