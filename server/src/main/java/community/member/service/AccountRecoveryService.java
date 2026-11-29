package community.member.service;

import community.admin.notification.service.AdminNotificationService;
import community.auth.service.MemberAuthCacheService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.dto.MemberDto;
import community.member.entity.Member;
import community.member.entity.SignupVerification;
import community.member.repository.MemberRepository;
import community.notification.service.MemberNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class AccountRecoveryService {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final char[] TEMP_PASSWORD_CHARS =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%^&*".toCharArray();
    private static final String GENERIC_RESET_SEND_MESSAGE = "입력한 정보가 일치하면 이메일로 안내를 보냈습니다.";
    private static final String FIND_ID_MESSAGE = "입력한 정보가 일치하면 일부 마스킹된 아이디를 확인할 수 있습니다.";
    private static final String TEMP_PASSWORD_MESSAGE = "임시 비밀번호를 이메일로 발급했습니다. 만료 전에 로그인해 비밀번호를 변경해주세요.";
    private static final String FIND_ID_IP_KEY_PREFIX = "account-recovery:find-id:ip-hourly:";
    private static final String FIND_ID_SUBJECT_KEY_PREFIX = "account-recovery:find-id:subject-hourly:";
    private static final String TEMP_PASSWORD_EMAIL_KEY_PREFIX = "account-recovery:temp-password:email-hourly:";
    private static final String TEMP_PASSWORD_IP_KEY_PREFIX = "account-recovery:temp-password:ip-hourly:";

    private final MemberRepository memberRepository;
    private final SignupVerificationService signupVerificationService;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender javaMailSender;
    private final RedisTemplate<String, String> redisTemplate;
    private final AdminNotificationService adminNotificationService;
    private final PasswordHistoryService passwordHistoryService;

    @Autowired(required = false)
    private MemberAuthCacheService memberAuthCacheService;
    private final MemberNotificationService memberNotificationService;

    @Value("${mail.address.master:${mail.address.admin:no-reply@docky.co.kr}}")
    private String senderAddress;

    @Value("${account-recovery.password-reset.temporary-password-expire-minutes:15}")
    private long temporaryPasswordExpireMinutes;

    @Value("${account-recovery.find-id.max-per-ip-per-hour:20}")
    private long maxFindIdPerIpPerHour;

    @Value("${account-recovery.find-id.max-per-subject-per-hour:5}")
    private long maxFindIdPerSubjectPerHour;

    @Value("${account-recovery.password-reset.temporary-password.max-per-email-per-hour:3}")
    private long maxTemporaryPasswordPerEmailPerHour;

    @Value("${account-recovery.password-reset.temporary-password.max-per-ip-per-hour:10}")
    private long maxTemporaryPasswordPerIpPerHour;

    public MemberDto.FindIdResponse findIds(MemberDto.FindIdRequest request, String clientIp) {
        String name = normalizeText(request.getName());
        String phone = normalizeText(request.getPhone());
        enforceFindIdRateLimit(name, phone, clientIp);

        List<String> maskedEmails = memberRepository
                .findByNameAndPhoneAndMemberStatus(name, phone, Member.MemberStatus.MEMBER_ACTIVE)
                .stream()
                .map(Member::getEmail)
                .filter(StringUtils::hasText)
                .map(this::maskEmail)
                .distinct()
                .collect(Collectors.toList());

        recordRecoveryAudit(
                "FIND_ID_REQUEST",
                "INFO",
                "아이디 찾기 요청",
                "maskedResultCount=" + maskedEmails.size() + ", actorIpHash=" + stableHash(normalizeClientIp(clientIp))
        );
        return new MemberDto.FindIdResponse(true, maskedEmails, FIND_ID_MESSAGE);
    }

    public MemberDto.AccountRecoveryAcceptedResponse sendPasswordResetVerification(String rawEmail, String clientIp) {
        String email = normalizeEmail(rawEmail);
        Optional<Member> member = findActiveLocalMember(email);
        if (member.isPresent()) {
            signupVerificationService.sendVerificationCode(email, clientIp, SignupVerification.Purpose.RESET_PASSWORD);
        } else {
            signupVerificationService.recordVerificationRequestAttempt(email, clientIp, SignupVerification.Purpose.RESET_PASSWORD);
        }

        recordRecoveryAudit(
                "RESET_PASSWORD_REQUEST",
                "INFO",
                "비밀번호 재설정 인증 요청",
                "target=" + maskEmail(email) + ", matched=" + member.isPresent()
        );
        return new MemberDto.AccountRecoveryAcceptedResponse(true, GENERIC_RESET_SEND_MESSAGE);
    }

    public MemberDto.PasswordResetConfirmResponse confirmPasswordResetVerification(String rawEmail, String code) {
        String email = normalizeEmail(rawEmail);
        try {
            MemberDto.EmailVerificationConfirmResponse response =
                    signupVerificationService.confirmVerificationCode(email, code, SignupVerification.Purpose.RESET_PASSWORD);
            recordRecoveryAudit(
                    "RESET_PASSWORD_VERIFICATION_SUCCESS",
                    "INFO",
                    "비밀번호 재설정 인증 성공",
                    "target=" + maskEmail(email)
            );
            return new MemberDto.PasswordResetConfirmResponse(true, response.getVerifiedAt(), "이메일 인증이 완료되었습니다.");
        } catch (BusinessLogicException exception) {
            recordRecoveryAudit(
                    "RESET_PASSWORD_VERIFICATION_FAILURE",
                    "WARN",
                    "비밀번호 재설정 인증 실패",
                    "target=" + maskEmail(email) + ", code=" + exception.getExceptionCode().name()
            );
            throw exception;
        }
    }

    public MemberDto.TemporaryPasswordIssueResponse issueTemporaryPassword(String rawEmail, String clientIp) {
        String email = normalizeEmail(rawEmail);
        enforceTemporaryPasswordRateLimit(email, clientIp);
        signupVerificationService.assertVerifiedEmail(email, SignupVerification.Purpose.RESET_PASSWORD);

        Member member = findActiveLocalMember(email)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_REQUIRED));
        String temporaryPassword = generateTemporaryPassword();
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(temporaryPasswordExpireMinutes);

        String encodedTemporaryPassword = passwordEncoder.encode(temporaryPassword);
        member.setPassword(encodedTemporaryPassword);
        member.setPasswordResetRequired(true);
        member.setTemporaryPasswordExpiresAt(expiresAt);
        member.setCredentialsInvalidatedAt(LocalDateTime.now().minusSeconds(1));
        memberRepository.save(member);
        passwordHistoryService.recordPassword(member.getMemberId(), encodedTemporaryPassword);
        memberNotificationService.createNotification(
                member.getMemberId(),
                "SECURITY",
                "WARNING",
                "임시 비밀번호가 발급되었습니다.",
                "로그인 후 즉시 새 비밀번호로 변경해야 합니다.",
                "/app/mypage",
                null
        );

        sendTemporaryPasswordMail(email, temporaryPassword, expiresAt);
        redisTemplate.delete(email);
        evictAuthCache(email);
        signupVerificationService.consumeVerifiedEmail(email, SignupVerification.Purpose.RESET_PASSWORD);
        recordRecoveryAudit(
                "TEMPORARY_PASSWORD_ISSUED",
                "WARN",
                "임시 비밀번호 발급",
                "target=" + maskEmail(email) + ", expiresAt=" + expiresAt
        );

        return new MemberDto.TemporaryPasswordIssueResponse(true, expiresAt, TEMP_PASSWORD_MESSAGE);
    }

    private void evictAuthCache(String email) {
        if (memberAuthCacheService != null) {
            memberAuthCacheService.evict(email);
        }
    }

    public MemberDto.RequiredPasswordChangeResponse changeRequiredPassword(long memberId,
                                                                           MemberDto.RequiredPasswordChangeRequest request) {
        Member member = memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));
        if (!member.isPasswordResetRequired()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (member.getTemporaryPasswordExpiresAt() == null
                || member.getTemporaryPasswordExpiresAt().isBefore(LocalDateTime.now())) {
            throw new BusinessLogicException(ExceptionCode.TEMPORARY_PASSWORD_EXPIRED);
        }
        if (!passwordEncoder.matches(request.getCurrentPassword(), member.getPassword())) {
            throw new BusinessLogicException(ExceptionCode.BAD_CREDENTIALS);
        }

        passwordHistoryService.assertNotRecentlyUsed(member.getMemberId(), request.getNewPassword(), member.getPassword());
        String encodedPassword = passwordEncoder.encode(request.getNewPassword());
        member.setPassword(encodedPassword);
        member.setPasswordResetRequired(false);
        member.setTemporaryPasswordExpiresAt(null);
        member.setCredentialsInvalidatedAt(LocalDateTime.now().minusSeconds(1));
        memberRepository.save(member);
        passwordHistoryService.recordPassword(member.getMemberId(), encodedPassword);
        redisTemplate.delete(member.getEmail());
        evictAuthCache(member.getEmail());
        memberNotificationService.createNotification(
                member.getMemberId(),
                "SECURITY",
                "INFO",
                "비밀번호가 변경되었습니다.",
                "임시 비밀번호 로그인 후 새 비밀번호로 변경되었습니다.",
                "/app/mypage",
                null
        );

        recordRecoveryAudit(
                "REQUIRED_PASSWORD_CHANGE_COMPLETED",
                "INFO",
                "강제 비밀번호 변경 완료",
                "target=" + maskEmail(member.getEmail())
        );
        return new MemberDto.RequiredPasswordChangeResponse(true, "비밀번호가 변경되었습니다. 다시 로그인해주세요.");
    }

    private Optional<Member> findActiveLocalMember(String email) {
        return memberRepository.findByEmail(email)
                .filter(member -> member.getMemberStatus() == Member.MemberStatus.MEMBER_ACTIVE)
                .filter(member -> member.getAuthProvider() == null || member.getAuthProvider() == Member.AuthProvider.LOCAL);
    }

    private void enforceFindIdRateLimit(String name, String phone, String clientIp) {
        String subjectHash = stableHash(name + "|" + phone);
        String ip = normalizeClientIp(clientIp);
        ensureWindowAllowance(FIND_ID_SUBJECT_KEY_PREFIX + subjectHash, maxFindIdPerSubjectPerHour);
        ensureWindowAllowance(FIND_ID_IP_KEY_PREFIX + ip, maxFindIdPerIpPerHour);
        incrementWithTtl(FIND_ID_SUBJECT_KEY_PREFIX + subjectHash, Duration.ofHours(1));
        incrementWithTtl(FIND_ID_IP_KEY_PREFIX + ip, Duration.ofHours(1));
    }

    private void enforceTemporaryPasswordRateLimit(String email, String clientIp) {
        String ip = normalizeClientIp(clientIp);
        ensureWindowAllowance(TEMP_PASSWORD_EMAIL_KEY_PREFIX + email, maxTemporaryPasswordPerEmailPerHour);
        ensureWindowAllowance(TEMP_PASSWORD_IP_KEY_PREFIX + ip, maxTemporaryPasswordPerIpPerHour);
        incrementWithTtl(TEMP_PASSWORD_EMAIL_KEY_PREFIX + email, Duration.ofHours(1));
        incrementWithTtl(TEMP_PASSWORD_IP_KEY_PREFIX + ip, Duration.ofHours(1));
    }

    private void ensureWindowAllowance(String key, long maxAllowed) {
        String currentValue = redisTemplate.opsForValue().get(key);
        long currentCount = currentValue == null ? 0L : Long.parseLong(currentValue);
        if (currentCount >= maxAllowed) {
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_REQUEST_RATE_LIMITED);
        }
    }

    private void incrementWithTtl(String key, Duration ttl) {
        Long updated = redisTemplate.opsForValue().increment(key);
        if (updated != null && updated == 1L) {
            redisTemplate.expire(key, ttl);
        }
    }

    private void sendTemporaryPasswordMail(String email, String temporaryPassword, LocalDateTime expiresAt) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (senderAddress != null && !senderAddress.isBlank()) {
            message.setFrom(senderAddress);
        }
        message.setTo(email);
        message.setSubject("[Docky] 임시 비밀번호 안내");
        message.setText("Docky 임시 비밀번호 안내\n\n"
                + "임시 비밀번호: " + temporaryPassword + "\n"
                + "만료 시간: " + expiresAt + "\n\n"
                + "로그인 후 즉시 새 비밀번호로 변경해야 서비스를 이용할 수 있습니다.\n"
                + "본인이 요청하지 않았다면 고객지원에 문의해주세요.");

        try {
            javaMailSender.send(message);
        } catch (MailException exception) {
            log.error("Failed to send temporary password email. emailDomain={}", emailDomain(email), exception);
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "임시 비밀번호 메일 발송에 실패했습니다. 잠시 후 다시 시도해주세요.");
        }
    }

    private String generateTemporaryPassword() {
        StringBuilder password = new StringBuilder();
        for (int i = 0; i < 14; i++) {
            password.append(TEMP_PASSWORD_CHARS[SECURE_RANDOM.nextInt(TEMP_PASSWORD_CHARS.length)]);
        }
        return password.toString();
    }

    private String maskEmail(String email) {
        if (!StringUtils.hasText(email)) {
            return "";
        }
        String trimmed = email.trim();
        int atIndex = trimmed.indexOf('@');
        if (atIndex <= 0 || atIndex == trimmed.length() - 1) {
            return "****";
        }
        String local = trimmed.substring(0, atIndex);
        String domain = trimmed.substring(atIndex);
        String visible = local.length() <= 2 ? local : local.substring(0, 2);
        return visible + "****" + domain;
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

    private String normalizeEmail(String email) {
        return email == null ? null : email.trim();
    }

    private String normalizeText(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
    }

    private String normalizeClientIp(String clientIp) {
        if (!StringUtils.hasText(clientIp)) {
            return "unknown";
        }
        return clientIp.trim();
    }

    private String stableHash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(String.valueOf(value).getBytes(StandardCharsets.UTF_8));
            return toHex(hashed).substring(0, 16);
        } catch (Exception exception) {
            return Integer.toHexString(String.valueOf(value).toLowerCase(Locale.ROOT).hashCode());
        }
    }

    private String toHex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            builder.append(String.format("%02x", value));
        }
        return builder.toString();
    }

    private void recordRecoveryAudit(String action, String severity, String title, String detail) {
        adminNotificationService.createNotification(
                "ACCOUNT_RECOVERY",
                severity,
                title,
                detail,
                "/app/admin/operations",
                null
        );
    }
}
