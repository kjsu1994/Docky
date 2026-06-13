package community.auth.session;

import community.auth.refreshtoken.RefreshToken;
import community.auth.refreshtoken.RefreshTokenCookieService;
import community.auth.refreshtoken.RefreshTokenHasher;
import community.auth.refreshtoken.RefreshTokenRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.notification.service.MemberNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class AuthSessionService {
    public static final String SESSION_ID_CLAIM = "sid";
    public static final String SESSION_ID_REQUEST_ATTRIBUTE = "community.auth.sessionId";

    private final RefreshTokenRepository refreshTokenRepository;
    private final RefreshTokenCookieService refreshTokenCookieService;
    private final MemberNotificationService memberNotificationService;

    public RefreshToken createSession(Member member,
                                      String rawRefreshToken,
                                      boolean remember,
                                      int refreshExpirationMinutes,
                                      HttpServletRequest request,
                                      String sessionId) {
        LocalDateTime now = LocalDateTime.now();
        RefreshToken token = new RefreshToken();
        token.setRefreshToken(RefreshTokenHasher.hash(rawRefreshToken));
        token.setMemberId(member.getMemberId());
        token.setSessionId(StringUtils.hasText(sessionId) ? sessionId : newSessionId());
        token.setRemember(remember);
        token.setDeviceLabel(deviceLabel(request));
        token.setClientIpHash(stableHash(clientIp(request)));
        token.setCreatedAt(now);
        token.setLastUsedAt(now);
        token.setExpiresAt(now.plusMinutes(refreshExpirationMinutes));
        return refreshTokenRepository.save(token);
    }

    public void markRefreshUsed(RefreshToken token,
                                Member member,
                                String rawRefreshToken,
                                boolean remember,
                                LocalDateTime expiresAt,
                                HttpServletRequest request,
                                String sessionId) {
        LocalDateTime now = LocalDateTime.now();
        token.setRefreshToken(RefreshTokenHasher.hash(rawRefreshToken));
        token.setMemberId(member.getMemberId());
        token.setSessionId(StringUtils.hasText(sessionId)
                ? sessionId
                : StringUtils.hasText(token.getSessionId()) ? token.getSessionId() : newSessionId());
        token.setRemember(remember);
        if (!StringUtils.hasText(token.getDeviceLabel())) {
            token.setDeviceLabel(deviceLabel(request));
        }
        if (!StringUtils.hasText(token.getClientIpHash())) {
            token.setClientIpHash(stableHash(clientIp(request)));
        }
        if (token.getCreatedAt() == null) {
            token.setCreatedAt(now);
        }
        token.setLastUsedAt(now);
        token.setExpiresAt(expiresAt);
        refreshTokenRepository.save(token);
    }

    @Transactional(readOnly = true)
    public RefreshToken findActiveRefreshToken(String rawRefreshToken) {
        RefreshToken token = findRefreshToken(rawRefreshToken);
        if (!token.isActive(LocalDateTime.now())) {
            throw new BusinessLogicException(ExceptionCode.REFRESH_TOKEN_NOT_FOUND);
        }
        return token;
    }

    public RefreshToken findRefreshToken(String rawRefreshToken) {
        if (!StringUtils.hasText(rawRefreshToken)) {
            throw new BusinessLogicException(ExceptionCode.REFRESH_TOKEN_NOT_FOUND);
        }
        String hashedRefreshToken = RefreshTokenHasher.hash(rawRefreshToken);
        return refreshTokenRepository.findByRefreshToken(hashedRefreshToken)
                .or(() -> refreshTokenRepository.findByRefreshToken(rawRefreshToken))
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.REFRESH_TOKEN_NOT_FOUND));
    }

    @Transactional(readOnly = true)
    public AuthSessionDto.SessionListResponse listSessions(Member member, HttpServletRequest request) {
        String currentTokenValue = currentRefreshTokenValue(request, false);
        LocalDateTime now = LocalDateTime.now();
        List<AuthSessionDto.SessionResponse> sessions = refreshTokenRepository
                .findByMemberIdAndRevokedAtIsNullOrderByLastUsedAtDescRefreshTokenIdDesc(member.getMemberId())
                .stream()
                .filter(token -> token.isActive(now))
                .map(token -> toResponse(token, currentTokenValue))
                .collect(Collectors.toList());
        return new AuthSessionDto.SessionListResponse(sessions);
    }

    public AuthSessionDto.SessionMutationResponse logoutOtherSessions(Member member, HttpServletRequest request) {
        String currentTokenValue = currentRefreshTokenValue(request, true);
        if (!StringUtils.hasText(currentTokenValue)) {
            throw new BusinessLogicException(ExceptionCode.REFRESH_TOKEN_NOT_FOUND);
        }
        int count = refreshTokenRepository.revokeActiveTokensExcept(member.getMemberId(), currentTokenValue, LocalDateTime.now());
        if (count > 0) {
            memberNotificationService.createNotification(
                    member.getMemberId(),
                    "SECURITY",
                    "INFO",
                    "다른 기기에서 로그아웃했습니다.",
                    "현재 기기를 제외한 활성 로그인 세션이 종료되었습니다.",
                    "/app/mypage",
                    null
            );
        }
        return new AuthSessionDto.SessionMutationResponse(count > 0, count);
    }

    public AuthSessionDto.SessionMutationResponse revokeSession(Member member, String sessionId, HttpServletRequest request) {
        if (!StringUtils.hasText(sessionId)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String currentTokenValue = currentRefreshTokenValue(request, true);
        RefreshToken token = refreshTokenRepository
                .findByMemberIdAndSessionIdAndRevokedAtIsNull(member.getMemberId(), sessionId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.TOKEN_NOT_FOUND));
        if (token.getRefreshToken().equals(currentTokenValue)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        token.revoke(LocalDateTime.now());
        refreshTokenRepository.save(token);
        memberNotificationService.createNotification(
                member.getMemberId(),
                "SECURITY",
                "INFO",
                "로그인 세션이 종료되었습니다.",
                "선택한 기기의 로그인 세션이 종료되었습니다.",
                "/app/mypage",
                null
        );
        return new AuthSessionDto.SessionMutationResponse(true, 1);
    }

    public void revokeCurrentSession(HttpServletRequest request) {
        resolveRefreshToken(request).ifPresent(rawToken -> {
            try {
                RefreshToken token = findRefreshToken(rawToken);
                token.revoke(LocalDateTime.now());
                refreshTokenRepository.save(token);
            } catch (BusinessLogicException ignored) {
                // Logout must stay idempotent for already-expired or legacy clients.
            }
        });
    }

    public java.util.Optional<String> resolveRefreshToken(HttpServletRequest request) {
        return refreshTokenCookieService.resolveRefreshToken(request)
                .or(() -> headerValue(request, "Refresh"));
    }

    public String newSessionId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    private AuthSessionDto.SessionResponse toResponse(RefreshToken token, String currentTokenValue) {
        return new AuthSessionDto.SessionResponse(
                token.getSessionId(),
                StringUtils.hasText(token.getDeviceLabel()) ? token.getDeviceLabel() : "Unknown device",
                StringUtils.hasText(currentTokenValue) && currentTokenValue.equals(token.getRefreshToken()),
                token.isRemember(),
                token.getCreatedAt(),
                token.getLastUsedAt(),
                token.getExpiresAt()
        );
    }

    private String currentRefreshTokenValue(HttpServletRequest request, boolean requireActive) {
        java.util.Optional<String> rawToken = resolveRefreshToken(request);
        if (rawToken.isEmpty()) {
            return null;
        }
        try {
            RefreshToken token = requireActive ? findActiveRefreshToken(rawToken.get()) : findRefreshToken(rawToken.get());
            return token.getRefreshToken();
        } catch (BusinessLogicException ex) {
            if (requireActive) {
                throw ex;
            }
            return RefreshTokenHasher.hash(rawToken.get());
        }
    }

    private java.util.Optional<String> headerValue(HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        if (!StringUtils.hasText(value)) {
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(value.replaceFirst("(?i)^Bearer\\s+", "").trim());
    }

    private String deviceLabel(HttpServletRequest request) {
        if (request == null) {
            return "Unknown device";
        }
        String userAgent = request.getHeader("User-Agent");
        if (!StringUtils.hasText(userAgent)) {
            return "Unknown device";
        }
        String normalized = userAgent.trim().replaceAll("\\s+", " ");
        if (normalized.length() <= 180) {
            return normalized;
        }
        return normalized.substring(0, 180);
    }

    private String clientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwardedFor)) {
            return forwardedFor.split(",")[0].trim();
        }
        return StringUtils.hasText(request.getRemoteAddr()) ? request.getRemoteAddr() : "unknown";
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
