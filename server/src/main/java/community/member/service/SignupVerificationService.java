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
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class SignupVerificationService {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String EMAIL_COOLDOWN_KEY_PREFIX = "signup:email-verification:cooldown:";
    private static final String EMAIL_HOURLY_KEY_PREFIX = "signup:email-verification:email-hourly:";
    private static final String IP_HOURLY_KEY_PREFIX = "signup:email-verification:ip-hourly:";
    private static final String VERIFY_FAILURE_KEY_PREFIX = "signup:email-verification:verify-fail:";
    private static final String EMAIL_CHECK_EMAIL_HOURLY_KEY_PREFIX = "signup:email-check:email-hourly:";
    private static final String EMAIL_CHECK_IP_HOURLY_KEY_PREFIX = "signup:email-check:ip-hourly:";

    private final SignupVerificationRepository signupVerificationRepository;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender javaMailSender;
    private final RedisTemplate<String, String> redisTemplate;

    @Value("${mail.address.master:${mail.address.admin:no-reply@ctfmon.shop}}")
    private String senderAddress;

    @Value("${signup.email-verification.expire-minutes:30}")
    private long verificationExpireMinutes;

    @Value("${signup.email-verification.request.cooldown-seconds:60}")
    private long requestCooldownSeconds;

    @Value("${signup.email-verification.request.max-per-email-per-hour:5}")
    private long maxRequestsPerEmailPerHour;

    @Value("${signup.email-verification.request.max-per-ip-per-hour:20}")
    private long maxRequestsPerIpPerHour;

    @Value("${signup.email-verification.confirm.max-failures:5}")
    private long maxVerificationFailures;

    @Value("${signup.email-check.max-per-email-per-hour:30}")
    private long maxEmailChecksPerEmailPerHour;

    @Value("${signup.email-check.max-per-ip-per-hour:120}")
    private long maxEmailChecksPerIpPerHour;

    public MemberDto.EmailVerificationSendResponse sendVerificationCode(String rawEmail, String clientIp) {
        String email = normalizeEmail(rawEmail);
        verifyEmailAvailable(email);
        enforceRequestRateLimit(email, normalizeClientIp(clientIp));

        String code = generateVerificationCode();
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(verificationExpireMinutes);

        SignupVerification signupVerification = signupVerificationRepository.findByEmail(email)
                .orElseGet(SignupVerification::new);
        signupVerification.setEmail(email);
        signupVerification.issueNewCode(passwordEncoder.encode(code), expiresAt);

        signupVerificationRepository.save(signupVerification);
        sendVerificationMail(email, code, expiresAt);
        recordRequestRateLimit(email, normalizeClientIp(clientIp));
        clearVerificationFailures(email);

        return new MemberDto.EmailVerificationSendResponse(email, true, expiresAt);
    }

    public MemberDto.EmailVerificationConfirmResponse confirmVerificationCode(String rawEmail, String rawCode) {
        String email = normalizeEmail(rawEmail);
        String code = rawCode == null ? "" : rawCode.trim();

        SignupVerification signupVerification = findByEmail(email);
        if (signupVerification.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_CODE_EXPIRED);
        }

        enforceVerificationFailureLimit(email, signupVerification.getExpiresAt());

        if (!passwordEncoder.matches(code, signupVerification.getVerificationCodeHash())) {
            recordVerificationFailure(email, signupVerification.getExpiresAt());
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_CODE_INVALID);
        }

        signupVerification.markVerified(LocalDateTime.now());
        clearVerificationFailures(email);

        return new MemberDto.EmailVerificationConfirmResponse(
                email,
                signupVerification.isVerified(),
                signupVerification.getVerifiedAt()
        );
    }

    public void recordEmailAvailabilityCheck(String rawEmail, String clientIp) {
        String email = normalizeEmail(rawEmail);
        String emailRateLimitKey = email == null ? "unknown" : email.toLowerCase(Locale.ROOT);
        String normalizedClientIp = normalizeClientIp(clientIp);

        ensureWindowAllowance(EMAIL_CHECK_EMAIL_HOURLY_KEY_PREFIX + emailRateLimitKey, maxEmailChecksPerEmailPerHour,
                "이메일 중복 확인 요청이 너무 잦습니다. 잠시 후 다시 시도해주세요.");
        ensureWindowAllowance(EMAIL_CHECK_IP_HOURLY_KEY_PREFIX + normalizedClientIp, maxEmailChecksPerIpPerHour,
                "현재 접속 위치에서 이메일 중복 확인 요청이 너무 잦습니다. 잠시 후 다시 시도해주세요.");

        incrementWithTtl(EMAIL_CHECK_EMAIL_HOURLY_KEY_PREFIX + emailRateLimitKey, Duration.ofHours(1));
        incrementWithTtl(EMAIL_CHECK_IP_HOURLY_KEY_PREFIX + normalizedClientIp, Duration.ofHours(1));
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
        message.setSubject("[CTFMON] 이메일 인증 코드");
        message.setText(buildMailBody(code, expiresAt));

        try {
            javaMailSender.send(message);
        } catch (MailException exception) {
            log.error("Failed to send signup verification email. emailDomain={}", emailDomain(email), exception);
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "인증 메일 발송에 실패했습니다. 잠시 후 다시 시도해주세요.");
        }
    }

    private String emailDomain(String email) {
        if (email == null) {
            return "unknown";
        }
        int atIndex = email.lastIndexOf('@');
        if (atIndex < 0 || atIndex == email.length() - 1) {
            return "unknown";
        }
        return email.substring(atIndex + 1);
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

    private String normalizeClientIp(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            return "unknown";
        }
        return clientIp.trim();
    }

    private void enforceRequestRateLimit(String email, String clientIp) {
        String cooldownKey = EMAIL_COOLDOWN_KEY_PREFIX + email;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(cooldownKey))) {
            Long remainingSeconds = redisTemplate.getExpire(cooldownKey);
            long waitSeconds = (remainingSeconds == null || remainingSeconds < 1L) ? requestCooldownSeconds : remainingSeconds;
            throw new BusinessLogicException(
                    ExceptionCode.EMAIL_VERIFICATION_REQUEST_RATE_LIMITED,
                    "다음 인증 코드는 " + waitSeconds + "초 후에 다시 요청할 수 있습니다."
            );
        }

        ensureWindowAllowance(EMAIL_HOURLY_KEY_PREFIX + email, maxRequestsPerEmailPerHour,
                "이 이메일은 시간당 인증 요청 한도를 초과했습니다.");
        ensureWindowAllowance(IP_HOURLY_KEY_PREFIX + clientIp, maxRequestsPerIpPerHour,
                "현재 접속 위치에서 시간당 인증 요청 한도를 초과했습니다.");
    }

    private void ensureWindowAllowance(String key, long maxAllowed, String message) {
        String currentValue = redisTemplate.opsForValue().get(key);
        long currentCount = currentValue == null ? 0L : Long.parseLong(currentValue);
        if (currentCount >= maxAllowed) {
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_REQUEST_RATE_LIMITED, message);
        }
    }

    private void recordRequestRateLimit(String email, String clientIp) {
        incrementWithTtl(EMAIL_COOLDOWN_KEY_PREFIX + email, Duration.ofSeconds(requestCooldownSeconds));
        incrementWithTtl(EMAIL_HOURLY_KEY_PREFIX + email, Duration.ofHours(1));
        incrementWithTtl(IP_HOURLY_KEY_PREFIX + clientIp, Duration.ofHours(1));
    }

    private void incrementWithTtl(String key, Duration ttl) {
        Long updated = redisTemplate.opsForValue().increment(key);
        if (updated != null && updated == 1L) {
            redisTemplate.expire(key, ttl);
        }
    }

    private void enforceVerificationFailureLimit(String email, LocalDateTime expiresAt) {
        String key = VERIFY_FAILURE_KEY_PREFIX + email;
        String currentValue = redisTemplate.opsForValue().get(key);
        long currentCount = currentValue == null ? 0L : Long.parseLong(currentValue);
        if (currentCount >= maxVerificationFailures) {
            long remainingMinutes = Math.max(1L, Duration.between(LocalDateTime.now(), expiresAt).toMinutes());
            throw new BusinessLogicException(
                    ExceptionCode.EMAIL_VERIFICATION_ATTEMPTS_EXCEEDED,
                    "인증 실패 횟수를 초과했습니다. 새 코드를 요청하거나 " + remainingMinutes + "분 후 다시 시도해주세요."
            );
        }
    }

    private void recordVerificationFailure(String email, LocalDateTime expiresAt) {
        String key = VERIFY_FAILURE_KEY_PREFIX + email;
        Long updated = redisTemplate.opsForValue().increment(key);
        if (updated != null && updated == 1L) {
            Duration ttl = Duration.between(LocalDateTime.now(), expiresAt);
            redisTemplate.expire(key, ttl.isNegative() ? Duration.ofMinutes(1) : ttl);
        }
    }

    private void clearVerificationFailures(String email) {
        redisTemplate.delete(VERIFY_FAILURE_KEY_PREFIX + email);
    }
}
