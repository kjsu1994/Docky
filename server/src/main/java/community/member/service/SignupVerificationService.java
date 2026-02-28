package community.member.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.dto.MemberDto;
import community.member.entity.Member;
import community.member.entity.SignupVerification;
import community.member.repository.MemberRepository;
import community.member.repository.SignupVerificationRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Optional;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class SignupVerificationService {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final SignupVerificationRepository signupVerificationRepository;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender javaMailSender;

    @Value("${mail.address.master:${mail.address.admin:no-reply@ctfmon.shop}}")
    private String senderAddress;

    @Value("${signup.email-verification.expire-minutes:30}")
    private long verificationExpireMinutes;

    public MemberDto.EmailVerificationSendResponse sendVerificationCode(String rawEmail) {
        String email = normalizeEmail(rawEmail);
        verifyEmailAvailable(email);

        String code = generateVerificationCode();
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(verificationExpireMinutes);

        SignupVerification signupVerification = signupVerificationRepository.findByEmail(email)
                .orElseGet(SignupVerification::new);
        signupVerification.setEmail(email);
        signupVerification.issueNewCode(passwordEncoder.encode(code), expiresAt);

        signupVerificationRepository.save(signupVerification);
        sendVerificationMail(email, code, expiresAt);

        return new MemberDto.EmailVerificationSendResponse(email, true, expiresAt);
    }

    public MemberDto.EmailVerificationConfirmResponse confirmVerificationCode(String rawEmail, String rawCode) {
        String email = normalizeEmail(rawEmail);
        String code = rawCode == null ? "" : rawCode.trim();

        SignupVerification signupVerification = findByEmail(email);
        if (signupVerification.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_CODE_EXPIRED);
        }

        if (!passwordEncoder.matches(code, signupVerification.getVerificationCodeHash())) {
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_CODE_INVALID);
        }

        signupVerification.markVerified(LocalDateTime.now());

        return new MemberDto.EmailVerificationConfirmResponse(
                email,
                signupVerification.isVerified(),
                signupVerification.getVerifiedAt()
        );
    }

    @Transactional(readOnly = true)
    public void assertVerifiedEmailForSignup(String rawEmail) {
        SignupVerification signupVerification = signupVerificationRepository.findByEmail(normalizeEmail(rawEmail))
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_REQUIRED));
        if (signupVerification.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_CODE_EXPIRED);
        }
        if (!signupVerification.isVerified()) {
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_REQUIRED);
        }
    }

    public void consumeVerifiedEmail(String rawEmail) {
        signupVerificationRepository.findByEmail(normalizeEmail(rawEmail))
                .ifPresent(signupVerificationRepository::delete);
    }

    private SignupVerification findByEmail(String email) {
        return signupVerificationRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_NOT_FOUND));
    }

    private void verifyEmailAvailable(String email) {
        Optional<Member> member = memberRepository.findByEmail(email);
        if (member.isPresent() && member.get().getMemberStatus() != Member.MemberStatus.MEMBER_QUIT) {
            throw new BusinessLogicException(ExceptionCode.MEMBER_EXISTS);
        }
    }

    private void sendVerificationMail(String email, String code, LocalDateTime expiresAt) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (senderAddress != null && !senderAddress.isBlank()) {
            message.setFrom(senderAddress);
        }
        message.setTo(email);
        message.setSubject("[CTFMON] Email verification code");
        message.setText(buildMailBody(code, expiresAt));

        try {
            javaMailSender.send(message);
        } catch (MailException exception) {
            log.error("Failed to send signup verification email. email={}", email, exception);
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "Failed to send verification email.");
        }
    }

    private String buildMailBody(String code, LocalDateTime expiresAt) {
        return "CTFMON 이메일 인증발송\n\n"
                + "인증코드: " + code + "\n"
                + "인증만료시간: " + expiresAt + "\n\n"
                + "이 이메일을 요청하지 않으셨다면 무시하셔도 됩니다.";
    }

    private String generateVerificationCode() {
        return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
    }

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim();
    }
}
