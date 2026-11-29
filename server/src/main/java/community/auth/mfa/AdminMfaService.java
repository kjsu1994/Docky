package community.auth.mfa;

import community.auth.session.AuthSessionService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminMfaService {
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String CHALLENGE_PREFIX = "admin:mfa:challenge:";
    private static final String VERIFIED_PREFIX = "admin:mfa:verified:";
    private static final String SEND_LIMIT_PREFIX = "admin:mfa:send-limit:";
    private static final long CHALLENGE_TTL_SECONDS = 5 * 60;
    private static final long VERIFIED_TTL_SECONDS = 12 * 60 * 60;
    private static final long SEND_LIMIT_SECONDS = 60;

    private final RedisTemplate<String, String> redisTemplate;
    private final JavaMailSender javaMailSender;

    @Value("${mail.address.master:${mail.address.admin:no-reply@docky.co.kr}}")
    private String senderAddress;

    public AdminMfaDto.StatusResponse status(Member member, HttpServletRequest request) {
        if (!isAdmin(member)) {
            return new AdminMfaDto.StatusResponse(false, true, 0);
        }
        String key = verifiedKey(sessionKey(request));
        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        boolean verified = ttl != null && ttl > 0;
        return new AdminMfaDto.StatusResponse(true, verified, Math.max(0L, ttl == null ? 0L : ttl));
    }

    public AdminMfaDto.SendResponse send(Member member, HttpServletRequest request) {
        requireAdmin(member);
        String sessionKey = sessionKey(request);
        String sendLimitKey = SEND_LIMIT_PREFIX + sessionKey;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(sendLimitKey))) {
            throw new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_REQUEST_RATE_LIMITED);
        }
        String code = generateCode();
        redisTemplate.opsForValue().set(challengeKey(sessionKey), stableHash(code), CHALLENGE_TTL_SECONDS, TimeUnit.SECONDS);
        redisTemplate.opsForValue().set(sendLimitKey, "1", SEND_LIMIT_SECONDS, TimeUnit.SECONDS);
        sendMail(member.getEmail(), code);
        return new AdminMfaDto.SendResponse(true, CHALLENGE_TTL_SECONDS);
    }

    public AdminMfaDto.ConfirmResponse confirm(Member member, HttpServletRequest request, String code) {
        requireAdmin(member);
        String sessionKey = sessionKey(request);
        String storedHash = redisTemplate.opsForValue().get(challengeKey(sessionKey));
        if (!StringUtils.hasText(storedHash) || !storedHash.equals(stableHash(code))) {
            throw new BusinessLogicException(ExceptionCode.ADMIN_MFA_CODE_INVALID);
        }
        redisTemplate.delete(challengeKey(sessionKey));
        redisTemplate.opsForValue().set(verifiedKey(sessionKey), "1", VERIFIED_TTL_SECONDS, TimeUnit.SECONDS);
        return new AdminMfaDto.ConfirmResponse(true, VERIFIED_TTL_SECONDS);
    }

    public boolean isVerified(HttpServletRequest request) {
        String sessionKey = sessionKey(request);
        return Boolean.TRUE.equals(redisTemplate.hasKey(verifiedKey(sessionKey)));
    }

    public boolean isAdmin(Member member) {
        return member != null
                && member.getRoles() != null
                && member.getRoles().stream().anyMatch(role -> "ROLE_ADMIN".equals(role) || "ROLE_MASTER".equals(role));
    }

    public boolean isAdmin(community.auth.service.MemberAuthCacheService.AuthMemberSnapshot snapshot) {
        return snapshot != null && snapshot.isAdmin();
    }

    public String sessionKey(HttpServletRequest request) {
        Object sessionId = request.getAttribute(AuthSessionService.SESSION_ID_REQUEST_ATTRIBUTE);
        if (sessionId instanceof String && StringUtils.hasText((String) sessionId)) {
            return "sid:" + sessionId;
        }
        String bearer = bearerToken(request);
        if (StringUtils.hasText(bearer)) {
            return "access:" + stableHash(bearer);
        }
        throw new BusinessLogicException(ExceptionCode.ADMIN_MFA_REQUIRED);
    }

    private void requireAdmin(Member member) {
        if (!isAdmin(member)) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
    }

    private String challengeKey(String sessionKey) {
        return CHALLENGE_PREFIX + sessionKey;
    }

    private String verifiedKey(String sessionKey) {
        return VERIFIED_PREFIX + sessionKey;
    }

    private String bearerToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (!StringUtils.hasText(authorization)
                || !authorization.regionMatches(true, 0, "Bearer ", 0, "Bearer ".length())) {
            return null;
        }
        return authorization.substring("Bearer ".length()).trim();
    }

    private String generateCode() {
        return String.valueOf(100000 + SECURE_RANDOM.nextInt(900000));
    }

    private void sendMail(String email, String code) {
        SimpleMailMessage message = new SimpleMailMessage();
        if (StringUtils.hasText(senderAddress)) {
            message.setFrom(senderAddress);
        }
        message.setTo(email);
        message.setSubject("[Docky] Admin verification code");
        message.setText("Docky admin verification code: " + code + "\n\n"
                + "This code expires in 5 minutes. If you did not request it, change your password immediately.");
        try {
            javaMailSender.send(message);
        } catch (MailException ex) {
            log.error("Failed to send admin MFA email. emailDomain={}, errorType={}", emailDomain(email), ex.getClass().getSimpleName(), ex);
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "Failed to send admin verification email.");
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

    private String stableHash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(String.valueOf(value).toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hashed.length * 2);
            for (byte item : hashed) {
                builder.append(String.format("%02x", item));
            }
            return builder.toString();
        } catch (Exception ex) {
            return Integer.toHexString(String.valueOf(value).hashCode());
        }
    }
}
