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
    private static final String RECOVERY_VERIFICATION_KEY_PREFIX = "account-recovery:email-verification:";
    private static final String EMAIL_CHECK_EMAIL_HOURLY_KEY_PREFIX = "signup:email-check:email-hourly:";
    private static final String EMAIL_CHECK_IP_HOURLY_KEY_PREFIX = "signup:email-check:ip-hourly:";

    private final SignupVerificationRepository signupVerificationRepository;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender javaMailSender;
    private final RedisTemplate<String, String> redisTemplate;

    @Value("${mail.address.master:${mail.address.admin:no-reply@docky.co.kr}}")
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
        return sendVerificationCode(rawEmail, clientIp, SignupVerification.Purpose.SIGNUP);
    }

    public MemberDto.EmailVerificationSendResponse sendVerificationCode(String rawEmail,
                                                                        String clientIp,
                                                                        SignupVerification.Purpose purpose) {
        SignupVerification.Purpose normalizedPurpose = normalizePurpose(purpose);
        String email = normalizeEmail(rawEmail);
        String normalizedClientIp = normalizeClientIp(clientIp);
        if (normalizedPurpose == SignupVerification.Purpose.SIGNUP) {
            verifyEmailAvailable(email);
        }
        enforceRequestRateLimit(email, normalizedClientIp, normalizedPurpose);

        String code = generateVerificationCode();
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(verificationExpireMinutes);

        SignupVerification signupVerification = signupVerificationRepository.findByEmailAndPurpose(email, normalizedPurpose)
                .orElseGet(SignupVerification::new);
        signupVerification.setEmail(email);
        signupVerification.setPurpose(normalizedPurpose);
        signupVerification.issueNewCode(passwordEncoder.encode(code), expiresAt);

        signupVerificationRepository.save(signupVerification);
        sendVerificationMail(email, code, expiresAt, normalizedPurpose);
        recordRequestRateLimit(email, normalizedClientIp, normalizedPurpose);
        clearVerificationFailures(email, normalizedPurpose);

        return new MemberDto.EmailVerificationSendResponse(email, true, expiresAt);
    }

    public void recordVerificationRequestAttempt(String rawEmail,
                                                 String clientIp,
                                                 SignupVerification.Purpose purpose) {
        SignupVerification.Purpose normalizedPurpose = normalizePurpose(purpose);
        String email = normalizeEmail(rawEmail);
        String normalizedClientIp = normalizeClientIp(clientIp);
        enforceRequestRateLimit(email, normalizedClientIp, normalizedPurpose);
        recordRequestRateLimit(email, normalizedClientIp, normalizedPurpose);
    }

    public MemberDto.EmailVerificationConfirmResponse confirmVerificationCode(String rawEmail, String rawCode) {
        return confirmVerificationCode(rawEmail, rawCode, SignupVerification.Purpose.SIGNUP);
    }

    public MemberDto.EmailVerificationConfirmResponse confirmVerificationCode(String rawEmail,
                                                                             String rawCode,
                                                                             SignupVerification.Purpose purpose) {
        SignupVerification.Purpose normalizedPurpose = normalizePurpose(purpose);
        String email = normalizeEmail(rawEmail);
        String code = rawCode == null ? "" : rawCode.trim();

        SignupVerification signupVerification = findByEmail(email, normalizedPurpose);
        if (signupVerification.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_CODE_EXPIRED);
        }

        enforceVerificationFailureLimit(email, normalizedPurpose, signupVerification.getExpiresAt(), signupVerification);

        if (!passwordEncoder.matches(code, signupVerification.getVerificationCodeHash())) {
            recordVerificationFailure(email, normalizedPurpose, signupVerification.getExpiresAt());
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_CODE_INVALID);
        }

        signupVerification.markVerified(LocalDateTime.now());
        clearVerificationFailures(email, normalizedPurpose);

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
                "?대찓??以묐났 ?뺤씤 ?붿껌???덈Т ??뒿?덈떎. ?좎떆 ???ㅼ떆 ?쒕룄?댁＜?몄슂.");
        ensureWindowAllowance(EMAIL_CHECK_IP_HOURLY_KEY_PREFIX + normalizedClientIp, maxEmailChecksPerIpPerHour,
                "?꾩옱 ?묒냽 ?꾩튂?먯꽌 ?대찓??以묐났 ?뺤씤 ?붿껌???덈Т ??뒿?덈떎. ?좎떆 ???ㅼ떆 ?쒕룄?댁＜?몄슂.");

        incrementWithTtl(EMAIL_CHECK_EMAIL_HOURLY_KEY_PREFIX + emailRateLimitKey, Duration.ofHours(1));
        incrementWithTtl(EMAIL_CHECK_IP_HOURLY_KEY_PREFIX + normalizedClientIp, Duration.ofHours(1));
    }

    @Transactional(readOnly = true)
    public void assertVerifiedEmailForSignup(String rawEmail) {
        assertVerifiedEmail(rawEmail, SignupVerification.Purpose.SIGNUP);
    }

    @Transactional(readOnly = true)
    public void assertVerifiedEmail(String rawEmail, SignupVerification.Purpose purpose) {
        SignupVerification signupVerification = signupVerificationRepository
                .findByEmailAndPurpose(normalizeEmail(rawEmail), normalizePurpose(purpose))
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_REQUIRED));
        if (signupVerification.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_CODE_EXPIRED);
        }
        if (!signupVerification.isVerified()) {
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_REQUIRED);
        }
    }

    public void consumeVerifiedEmail(String rawEmail) {
        consumeVerifiedEmail(rawEmail, SignupVerification.Purpose.SIGNUP);
    }

    public void consumeVerifiedEmail(String rawEmail, SignupVerification.Purpose purpose) {
        signupVerificationRepository.findByEmailAndPurpose(normalizeEmail(rawEmail), normalizePurpose(purpose))
                .ifPresent(signupVerificationRepository::delete);
    }

    private SignupVerification findByEmail(String email, SignupVerification.Purpose purpose) {
        return signupVerificationRepository.findByEmailAndPurpose(email, purpose)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_NOT_FOUND));
    }

    private void verifyEmailAvailable(String email) {
        Optional<Member> member = memberRepository.findByEmail(email);
        if (member.isPresent() && member.get().getMemberStatus() != Member.MemberStatus.MEMBER_QUIT) {
            throw new BusinessLogicException(ExceptionCode.MEMBER_EXISTS);
        }
    }

    private void sendVerificationMail(String email,
                                      String code,
                                      LocalDateTime expiresAt,
                                      SignupVerification.Purpose purpose) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (senderAddress != null && !senderAddress.isBlank()) {
            message.setFrom(senderAddress);
        }
        message.setTo(email);
        message.setSubject(mailSubject(purpose));
        message.setText(buildMailBody(code, expiresAt, purpose));

        try {
            javaMailSender.send(message);
        } catch (MailException exception) {
            log.error("Failed to send signup verification email. emailDomain={}, purpose={}",
                    emailDomain(email),
                    purpose,
                    exception);
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "?몄쬆 硫붿씪 諛쒖넚???ㅽ뙣?덉뒿?덈떎. ?좎떆 ???ㅼ떆 ?쒕룄?댁＜?몄슂.");
        }
    }

    private String mailSubject(SignupVerification.Purpose purpose) {
        if (purpose == SignupVerification.Purpose.RESET_PASSWORD) {
            return "[Docky] 비밀번호 찾기 인증 코드";
        }
        if (purpose == SignupVerification.Purpose.FIND_ID) {
            return "[Docky] 아이디 찾기 인증 코드";
        }
        return "[Docky] 이메일 인증 코드";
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

    private String buildMailBody(String code, LocalDateTime expiresAt, SignupVerification.Purpose purpose) {
        String title = purpose == SignupVerification.Purpose.RESET_PASSWORD
                ? "Docky 비밀번호 찾기 인증"
                : "Docky 이메일 인증";
        return title + "\n\n"
                + "인증번호: " + code + "\n"
                + "인증 만료 시간: " + expiresAt + "\n\n"
                + "본인이 요청하지 않았다면 이 메일을 무시해주세요.";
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

    private SignupVerification.Purpose normalizePurpose(SignupVerification.Purpose purpose) {
        return purpose == null ? SignupVerification.Purpose.SIGNUP : purpose;
    }

    private void enforceRequestRateLimit(String email, String clientIp, SignupVerification.Purpose purpose) {
        String cooldownKey = cooldownKey(email, purpose);
        if (Boolean.TRUE.equals(redisTemplate.hasKey(cooldownKey))) {
            Long remainingSeconds = redisTemplate.getExpire(cooldownKey);
            long waitSeconds = (remainingSeconds == null || remainingSeconds < 1L) ? requestCooldownSeconds : remainingSeconds;
            throw new BusinessLogicException(
                    ExceptionCode.EMAIL_VERIFICATION_REQUEST_RATE_LIMITED,
                    "?ㅼ쓬 ?몄쬆 肄붾뱶??" + waitSeconds + "珥??꾩뿉 ?ㅼ떆 ?붿껌?????덉뒿?덈떎."
            );
        }

        ensureWindowAllowance(emailHourlyKey(email, purpose), maxRequestsPerEmailPerHour,
                "???대찓?쇱? ?쒓컙???몄쬆 ?붿껌 ?쒕룄瑜?珥덇낵?덉뒿?덈떎.");
        ensureWindowAllowance(ipHourlyKey(clientIp, purpose), maxRequestsPerIpPerHour,
                "?꾩옱 ?묒냽 ?꾩튂?먯꽌 ?쒓컙???몄쬆 ?붿껌 ?쒕룄瑜?珥덇낵?덉뒿?덈떎.");
    }

    private void ensureWindowAllowance(String key, long maxAllowed, String message) {
        String currentValue = redisTemplate.opsForValue().get(key);
        long currentCount = currentValue == null ? 0L : Long.parseLong(currentValue);
        if (currentCount >= maxAllowed) {
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_REQUEST_RATE_LIMITED, message);
        }
    }

    private void recordRequestRateLimit(String email, String clientIp, SignupVerification.Purpose purpose) {
        incrementWithTtl(cooldownKey(email, purpose), Duration.ofSeconds(requestCooldownSeconds));
        incrementWithTtl(emailHourlyKey(email, purpose), Duration.ofHours(1));
        incrementWithTtl(ipHourlyKey(clientIp, purpose), Duration.ofHours(1));
    }

    private void incrementWithTtl(String key, Duration ttl) {
        Long updated = redisTemplate.opsForValue().increment(key);
        if (updated != null && updated == 1L) {
            redisTemplate.expire(key, ttl);
        }
    }

    private void enforceVerificationFailureLimit(String email,
                                                 SignupVerification.Purpose purpose,
                                                 LocalDateTime expiresAt,
                                                 SignupVerification signupVerification) {
        String key = verificationFailureKey(email, purpose);
        String currentValue = redisTemplate.opsForValue().get(key);
        long currentCount = currentValue == null ? 0L : Long.parseLong(currentValue);
        if (currentCount >= maxVerificationFailures) {
            signupVerificationRepository.delete(signupVerification);
            clearVerificationFailures(email, purpose);
            long remainingMinutes = Math.max(1L, Duration.between(LocalDateTime.now(), expiresAt).toMinutes());
            throw new BusinessLogicException(
                    ExceptionCode.EMAIL_VERIFICATION_ATTEMPTS_EXCEEDED,
                    "?몄쬆 ?ㅽ뙣 ?잛닔瑜?珥덇낵?덉뒿?덈떎. ??肄붾뱶瑜??붿껌?섍굅??" + remainingMinutes + "遺????ㅼ떆 ?쒕룄?댁＜?몄슂."
            );
        }
    }

    private void recordVerificationFailure(String email, SignupVerification.Purpose purpose, LocalDateTime expiresAt) {
        String key = verificationFailureKey(email, purpose);
        Long updated = redisTemplate.opsForValue().increment(key);
        if (updated != null && updated == 1L) {
            Duration ttl = Duration.between(LocalDateTime.now(), expiresAt);
            redisTemplate.expire(key, ttl.isNegative() ? Duration.ofMinutes(1) : ttl);
        }
    }

    private void clearVerificationFailures(String email, SignupVerification.Purpose purpose) {
        redisTemplate.delete(verificationFailureKey(email, purpose));
    }

    private String cooldownKey(String email, SignupVerification.Purpose purpose) {
        if (purpose == SignupVerification.Purpose.SIGNUP) {
            return EMAIL_COOLDOWN_KEY_PREFIX + email;
        }
        return purposePrefix(purpose) + "cooldown:" + email;
    }

    private String emailHourlyKey(String email, SignupVerification.Purpose purpose) {
        if (purpose == SignupVerification.Purpose.SIGNUP) {
            return EMAIL_HOURLY_KEY_PREFIX + email;
        }
        return purposePrefix(purpose) + "email-hourly:" + email;
    }

    private String ipHourlyKey(String clientIp, SignupVerification.Purpose purpose) {
        if (purpose == SignupVerification.Purpose.SIGNUP) {
            return IP_HOURLY_KEY_PREFIX + clientIp;
        }
        return purposePrefix(purpose) + "ip-hourly:" + clientIp;
    }

    private String verificationFailureKey(String email, SignupVerification.Purpose purpose) {
        if (purpose == SignupVerification.Purpose.SIGNUP) {
            return VERIFY_FAILURE_KEY_PREFIX + email;
        }
        return purposePrefix(purpose) + "verify-fail:" + email;
    }

    private String purposePrefix(SignupVerification.Purpose purpose) {
        return RECOVERY_VERIFICATION_KEY_PREFIX
                + purpose.name().toLowerCase(Locale.ROOT).replace('_', '-')
                + ":";
    }
}
