package community.member.service;

import community.admin.notification.service.AdminNotificationService;
import community.member.dto.MemberDto;
import community.member.entity.Member;
import community.member.entity.SignupVerification;
import community.member.repository.MemberRepository;
import community.notification.service.MemberNotificationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccountRecoveryServiceTest {

    @Test
    void findIdsReturnsOnlyMaskedEmails() {
        Fixture fixture = fixture();
        Member member = activeLocalMember("hojun@gmail.com");
        when(fixture.memberRepository.findByNameAndPhoneAndMemberStatus("홍길동", "010-1111-2222", Member.MemberStatus.MEMBER_ACTIVE))
                .thenReturn(List.of(member));
        allowRedisWindow(fixture);

        MemberDto.FindIdRequest request = new MemberDto.FindIdRequest();
        request.setName(" 홍길동 ");
        request.setPhone("010-1111-2222");

        MemberDto.FindIdResponse response = fixture.service.findIds(request, "203.0.113.7");

        assertThat(response.getMaskedEmails()).containsExactly("ho****@gmail.com");
        assertThat(response.getMaskedEmails()).doesNotContain("hojun@gmail.com");
    }

    @Test
    void passwordResetSendDoesNotExposeMissingAccounts() {
        Fixture fixture = fixture();
        when(fixture.memberRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        MemberDto.AccountRecoveryAcceptedResponse response =
                fixture.service.sendPasswordResetVerification("missing@example.com", "203.0.113.7");

        assertThat(response.isAccepted()).isTrue();
        verify(fixture.signupVerificationService)
                .recordVerificationRequestAttempt("missing@example.com", "203.0.113.7", SignupVerification.Purpose.RESET_PASSWORD);
        verify(fixture.signupVerificationService, never())
                .sendVerificationCode(anyString(), anyString(), any(SignupVerification.Purpose.class));
    }

    @Test
    void issueTemporaryPasswordSetsForcedChangeStateAndSendsMail() {
        Fixture fixture = fixture();
        Member member = activeLocalMember("reset@example.com");
        when(fixture.memberRepository.findByEmail("reset@example.com")).thenReturn(Optional.of(member));
        when(fixture.passwordEncoder.encode(anyString())).thenReturn("encoded-temporary-password");
        doNothing().when(fixture.javaMailSender).send(any(SimpleMailMessage.class));
        allowRedisWindow(fixture);

        MemberDto.TemporaryPasswordIssueResponse response =
                fixture.service.issueTemporaryPassword("reset@example.com", "203.0.113.7");

        assertThat(response.isIssued()).isTrue();
        assertThat(member.isPasswordResetRequired()).isTrue();
        assertThat(member.getTemporaryPasswordExpiresAt()).isNotNull();
        assertThat(member.getCredentialsInvalidatedAt()).isNotNull();
        assertThat(member.getPassword()).isEqualTo("encoded-temporary-password");
        verify(fixture.signupVerificationService).assertVerifiedEmail("reset@example.com", SignupVerification.Purpose.RESET_PASSWORD);
        verify(fixture.signupVerificationService).consumeVerifiedEmail("reset@example.com", SignupVerification.Purpose.RESET_PASSWORD);
        verify(fixture.redisTemplate).delete("reset@example.com");

        ArgumentCaptor<SimpleMailMessage> mailCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(fixture.javaMailSender).send(mailCaptor.capture());
        assertThat(mailCaptor.getValue().getText()).contains("임시 비밀번호");
    }

    @Test
    void changeRequiredPasswordClearsForcedChangeState() {
        Fixture fixture = fixture();
        Member member = activeLocalMember("reset@example.com");
        member.setMemberId(10L);
        member.setPassword("encoded-temporary-password");
        member.setPasswordResetRequired(true);
        member.setTemporaryPasswordExpiresAt(LocalDateTime.now().plusMinutes(10));
        when(fixture.memberRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(member));
        when(fixture.passwordEncoder.matches("temporary", "encoded-temporary-password")).thenReturn(true);
        when(fixture.passwordEncoder.encode("NewPass123!")).thenReturn("encoded-new-password");

        MemberDto.RequiredPasswordChangeRequest request = new MemberDto.RequiredPasswordChangeRequest();
        request.setCurrentPassword("temporary");
        request.setNewPassword("NewPass123!");

        MemberDto.RequiredPasswordChangeResponse response = fixture.service.changeRequiredPassword(10L, request);

        assertThat(response.isChanged()).isTrue();
        assertThat(member.isPasswordResetRequired()).isFalse();
        assertThat(member.getTemporaryPasswordExpiresAt()).isNull();
        assertThat(member.getPassword()).isEqualTo("encoded-new-password");
        verify(fixture.redisTemplate).delete("reset@example.com");
    }

    private Fixture fixture() {
        @SuppressWarnings("unchecked")
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        AccountRecoveryService service = new AccountRecoveryService(
                mock(MemberRepository.class),
                mock(SignupVerificationService.class),
                mock(PasswordEncoder.class),
                mock(JavaMailSender.class),
                redisTemplate,
                mock(AdminNotificationService.class),
                mock(PasswordHistoryService.class),
                mock(MemberNotificationService.class)
        );
        ReflectionTestUtils.setField(service, "temporaryPasswordExpireMinutes", 15L);
        ReflectionTestUtils.setField(service, "maxFindIdPerIpPerHour", 20L);
        ReflectionTestUtils.setField(service, "maxFindIdPerSubjectPerHour", 5L);
        ReflectionTestUtils.setField(service, "maxTemporaryPasswordPerEmailPerHour", 3L);
        ReflectionTestUtils.setField(service, "maxTemporaryPasswordPerIpPerHour", 10L);
        return new Fixture(service, redisTemplate, valueOperations);
    }

    private void allowRedisWindow(Fixture fixture) {
        when(fixture.valueOperations.get(anyString())).thenReturn(null);
        when(fixture.valueOperations.increment(anyString())).thenReturn(1L);
        when(fixture.redisTemplate.expire(anyString(), any(Duration.class))).thenReturn(true);
    }

    private Member activeLocalMember(String email) {
        Member member = new Member();
        member.setEmail(email);
        member.setName("홍길동");
        member.setPhone("010-1111-2222");
        member.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
        member.setAuthProvider(Member.AuthProvider.LOCAL);
        return member;
    }

    private static class Fixture {
        private final AccountRecoveryService service;
        private final MemberRepository memberRepository;
        private final SignupVerificationService signupVerificationService;
        private final PasswordEncoder passwordEncoder;
        private final JavaMailSender javaMailSender;
        private final RedisTemplate<String, String> redisTemplate;
        private final ValueOperations<String, String> valueOperations;

        private Fixture(AccountRecoveryService service,
                        RedisTemplate<String, String> redisTemplate,
                        ValueOperations<String, String> valueOperations) {
            this.service = service;
            this.redisTemplate = redisTemplate;
            this.valueOperations = valueOperations;
            this.memberRepository = (MemberRepository) ReflectionTestUtils.getField(service, "memberRepository");
            this.signupVerificationService = (SignupVerificationService) ReflectionTestUtils.getField(service, "signupVerificationService");
            this.passwordEncoder = (PasswordEncoder) ReflectionTestUtils.getField(service, "passwordEncoder");
            this.javaMailSender = (JavaMailSender) ReflectionTestUtils.getField(service, "javaMailSender");
        }
    }
}
