package community.admin.sanction.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.notification.entity.AdminNotification;
import community.admin.notification.repository.AdminNotificationRepository;
import community.admin.notification.service.AdminNotificationService;
import community.admin.sanction.dto.AdminSanctionDto;
import community.admin.sanction.entity.AdminSanction;
import community.admin.sanction.repository.AdminSanctionRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminSanctionService {
    private static final int PAGE_SIZE_MAX = 50;
    private static final String RELEASE_REQUEST_EMAIL_HOURLY_KEY_PREFIX = "admin:sanction-release-request:email-hourly:";
    private static final String RELEASE_REQUEST_IP_HOURLY_KEY_PREFIX = "admin:sanction-release-request:ip-hourly:";
    private static final String RELEASE_REQUEST_NOTIFICATION_COOLDOWN_KEY_PREFIX = "admin:sanction-release-request:notification:";
    private static final String RELEASE_REQUEST_NOTIFICATION_TYPE = "MEMBER_SANCTION_RELEASE_REQUESTED";
    private static final String RELEASED_NOTIFICATION_TYPE = "MEMBER_SANCTION_RELEASED";
    private static final String RELEASE_REQUEST_ACCEPTED_MESSAGE = "요청이 접수되었습니다. 확인 가능한 경우 관리자에게 전달됩니다.";

    private final AdminSanctionRepository adminSanctionRepository;
    private final MemberRepository memberRepository;
    private final AdminNotificationService adminNotificationService;
    private final AdminNotificationRepository adminNotificationRepository;
    private final ObjectMapper objectMapper;
    private final RedisTemplate<String, String> redisTemplate;

    @Value("${admin.sanction.release-request.max-per-email-per-hour:3}")
    private long maxReleaseRequestsPerEmailPerHour;

    @Value("${admin.sanction.release-request.max-per-ip-per-hour:30}")
    private long maxReleaseRequestsPerIpPerHour;

    public AdminSanctionDto.Response createSanction(AdminSanctionDto.CreateRequest request) {
        Member actor = findLoginMember();
        Long targetMemberId = request.getMemberId();
        if (targetMemberId == null || targetMemberId <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (isMemberSanctionActive(targetMemberId)) {
            throw new BusinessLogicException(ExceptionCode.ACTIVE_SANCTION_EXISTS);
        }
        Member target = memberRepository.findById(targetMemberId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));

        AdminSanction sanction = new AdminSanction();
        sanction.setTargetMember(target);
        sanction.setSanctionType(AdminSanction.SanctionType.ACCOUNT_SUSPEND);
        sanction.setSanctionStatus(AdminSanction.SanctionStatus.ACTIVE);
        sanction.setReason(request.getReason());
        sanction.setStartsAt(LocalDateTime.now());
        sanction.setEndsAt(request.getDays() == null || request.getDays() <= 0
                ? null
                : LocalDateTime.now().plusDays(request.getDays()));

        AdminSanction saved = adminSanctionRepository.save(sanction);

        adminNotificationService.createNotification(
                "MEMBER_SANCTION_CREATED",
                "HIGH",
                "회원 제재 등록",
                "제재 대상: " + target.getEmail() + ", 사유: " + request.getReason(),
                "/app/admin/anomalies",
                "{\"sanctionId\":" + saved.getSanctionId() + "}"
        );

        return toResponse(saved);
    }

    public AdminSanctionDto.Response releaseSanction(long sanctionId, AdminSanctionDto.ReleaseRequest request) {
        Member actor = findLoginMember();
        AdminSanction sanction = adminSanctionRepository.findById(sanctionId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.NOT_ACCEPTABLE));

        if (sanction.getSanctionStatus() == AdminSanction.SanctionStatus.RELEASED) {
            markReleaseRequestNotificationRead(request.getNotificationId(), sanction.getSanctionId());
            return toResponse(sanction);
        }

        sanction.setSanctionStatus(AdminSanction.SanctionStatus.RELEASED);
        sanction.setReleaseReason(request.getReason());
        sanction.setReleasedByMemberId(actor.getMemberId());
        sanction.setReleasedByEmail(actor.getEmail());
        sanction.setReleasedAt(LocalDateTime.now());

        AdminSanction saved = adminSanctionRepository.save(sanction);
        markReleaseRequestNotificationRead(request.getNotificationId(), saved.getSanctionId());
        notifySanctionReleased(saved, actor);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public AdminSanctionDto.PageResponse getSanctions(String status, int page, int size) {
        int normalizedPage = Math.max(1, page);
        int normalizedSize = safeSize(size);

        if ("ACTIVE".equalsIgnoreCase(status)) {
            return getActiveSanctionsDeduplicated(normalizedPage, normalizedSize);
        }

        Pageable pageable = PageRequest.of(Math.max(0, normalizedPage - 1), normalizedSize);
        Page<AdminSanction> result;
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            result = adminSanctionRepository.findAllByOrderByCreatedAtDescSanctionIdDesc(pageable);
        } else {
            result = adminSanctionRepository.findBySanctionStatusOrderByCreatedAtDescSanctionIdDesc(
                    AdminSanction.SanctionStatus.valueOf(status.toUpperCase()),
                    pageable
            );
        }

        List<AdminSanctionDto.Response> items = result.getContent().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());

        return new AdminSanctionDto.PageResponse(items, normalizedPage, normalizedSize, result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public boolean isMemberSanctionActive(long memberId) {
        LocalDateTime now = LocalDateTime.now();
        return adminSanctionRepository.existsByTargetMemberMemberIdAndSanctionStatusAndStartsAtLessThanEqualAndEndsAtGreaterThanEqual(
                memberId, AdminSanction.SanctionStatus.ACTIVE, now, now)
                || adminSanctionRepository.existsByTargetMemberMemberIdAndSanctionStatusAndStartsAtLessThanEqualAndEndsAtIsNull(
                memberId, AdminSanction.SanctionStatus.ACTIVE, now);
    }

    @Transactional(readOnly = true)
    public Optional<AdminSanctionDto.ActiveInfoResponse> getActiveSanctionInfoByMemberId(long memberId) {
        LocalDateTime now = LocalDateTime.now();
        return adminSanctionRepository.findTopByTargetMemberMemberIdAndSanctionStatusOrderByCreatedAtDescSanctionIdDesc(
                        memberId, AdminSanction.SanctionStatus.ACTIVE)
                .filter(sanction -> sanction.getStartsAt() != null && !sanction.getStartsAt().isAfter(now))
                .filter(sanction -> sanction.getEndsAt() == null || !sanction.getEndsAt().isBefore(now))
                .map(sanction -> new AdminSanctionDto.ActiveInfoResponse(
                        sanction.getSanctionId(),
                        sanction.getReason(),
                        sanction.getStartsAt(),
                        sanction.getEndsAt()
                ));
    }

    @Transactional(readOnly = true)
    public Optional<AdminSanctionDto.ActiveInfoResponse> getActiveSanctionInfoByEmail(String email) {
        if (email == null || email.isBlank()) return Optional.empty();
        return memberRepository.findByEmail(email)
                .flatMap(member -> getActiveSanctionInfoByMemberId(member.getMemberId()));
    }

    public AdminSanctionDto.ReleaseRequestCreateResponse createReleaseRequest(AdminSanctionDto.ReleaseRequestCreateRequest request) {
        return createReleaseRequest(request, "unknown");
    }

    public AdminSanctionDto.ReleaseRequestCreateResponse createReleaseRequest(AdminSanctionDto.ReleaseRequestCreateRequest request,
                                                                              String clientIp) {
        String email = request.getEmail() == null ? "" : request.getEmail().trim();
        recordPublicReleaseRequestAttempt(email, clientIp);
        Optional<Member> targetOptional = memberRepository.findByEmail(email);
        if (targetOptional.isEmpty()) {
            return releaseRequestAcceptedResponse(email);
        }
        Member target = targetOptional.get();

        Optional<AdminSanctionDto.ActiveInfoResponse> activeSanctionOptional = getActiveSanctionInfoByMemberId(target.getMemberId());
        if (activeSanctionOptional.isEmpty()) {
            return releaseRequestAcceptedResponse(email);
        }
        AdminSanctionDto.ActiveInfoResponse activeSanction = activeSanctionOptional.get();

        String notificationCooldownKey = RELEASE_REQUEST_NOTIFICATION_COOLDOWN_KEY_PREFIX + activeSanction.getSanctionId();
        Boolean firstRequestInWindow = redisTemplate.opsForValue()
                .setIfAbsent(notificationCooldownKey, "1", Duration.ofHours(1));
        if (Boolean.FALSE.equals(firstRequestInWindow)) {
            return releaseRequestAcceptedResponse(email);
        }

        String requestReason = request.getRequestReason() == null ? "" : request.getRequestReason().trim();
        String message = "제재 대상: " + target.getEmail()
                + ", 제재 ID: " + activeSanction.getSanctionId()
                + ", 제재 사유: " + activeSanction.getReason()
                + ", 해제 요청 사유: " + (requestReason.isBlank() ? "미입력" : requestReason);

        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(Map.of(
                    "memberEmail", target.getEmail(),
                    "sanctionId", activeSanction.getSanctionId(),
                    "sanctionReason", activeSanction.getReason(),
                    "requestReason", requestReason
            ));
        } catch (Exception e) {
            payloadJson = "{\"memberEmail\":\"" + target.getEmail() + "\",\"sanctionId\":" + activeSanction.getSanctionId() + "}";
        }

        adminNotificationService.createNotification(
                RELEASE_REQUEST_NOTIFICATION_TYPE,
                "MEDIUM",
                "회원 제재 해제 요청",
                message,
                "/app/admin/anomalies",
                payloadJson
        );

        return releaseRequestAcceptedResponse(email);
    }

    @Transactional(readOnly = true)
    public AdminSanctionDto.ReleaseRequestPageResponse getPendingReleaseRequests(int page, int size) {
        int normalizedPage = Math.max(1, page);
        int normalizedSize = safeSize(size);
        Pageable pageable = PageRequest.of(normalizedPage - 1, normalizedSize);
        Page<AdminNotification> result = adminNotificationRepository.findByNotificationTypeAndReadYnOrderByCreatedAtDescNotificationIdDesc(
                RELEASE_REQUEST_NOTIFICATION_TYPE,
                false,
                pageable
        );

        List<AdminSanctionDto.ReleaseRequestItemResponse> items = result.getContent().stream()
                .map(this::toReleaseRequestItem)
                .collect(Collectors.toList());

        return new AdminSanctionDto.ReleaseRequestPageResponse(items, normalizedPage, normalizedSize, result.getTotalElements(), result.getTotalPages());
    }

    private Member findLoginMember() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return memberRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));
    }

    private AdminSanctionDto.Response toResponse(AdminSanction sanction) {
        return new AdminSanctionDto.Response(
                sanction.getSanctionId(),
                sanction.getTargetMember().getMemberId(),
                sanction.getTargetMember().getEmail(),
                sanction.getSanctionType().name(),
                sanction.getSanctionStatus().name(),
                sanction.getReason(),
                sanction.getStartsAt(),
                sanction.getEndsAt(),
                sanction.getReleaseReason(),
                sanction.getReleasedByEmail(),
                sanction.getReleasedAt(),
                sanction.getCreatedAt()
        );
    }

    private AdminSanctionDto.PageResponse getActiveSanctionsDeduplicated(int page, int size) {
        LocalDateTime now = LocalDateTime.now();
        Pageable pageable = PageRequest.of(page - 1, size);
        Page<AdminSanction> result = adminSanctionRepository.findCurrentActiveLatestByMember(
                AdminSanction.SanctionStatus.ACTIVE,
                now,
                pageable
        );

        List<AdminSanctionDto.Response> items = result.getContent().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());

        return new AdminSanctionDto.PageResponse(items, page, size, result.getTotalElements(), result.getTotalPages());
    }

    private AdminSanctionDto.ReleaseRequestItemResponse toReleaseRequestItem(AdminNotification notification) {
        Map<String, Object> payload = parsePayload(notification.getPayloadJson());
        Long sanctionId = toLong(payload.get("sanctionId"));
        String memberEmail = toString(payload.get("memberEmail"));
        String sanctionReason = toString(payload.get("sanctionReason"));
        String requestReason = toString(payload.get("requestReason"));

        return new AdminSanctionDto.ReleaseRequestItemResponse(
                notification.getNotificationId(),
                sanctionId,
                memberEmail,
                sanctionReason,
                requestReason,
                notification.getMessage(),
                notification.getCreatedAt()
        );
    }

    private Map<String, Object> parsePayload(String payloadJson) {
        if (payloadJson == null || payloadJson.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(payloadJson, new TypeReference<Map<String, Object>>() {});
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    private String toString(Object value) {
        if (value == null) return "";
        return String.valueOf(value);
    }

    private Long toLong(Object value) {
        if (value == null) return null;
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void markReleaseRequestNotificationRead(Long notificationId, Long sanctionId) {
        if (notificationId == null || sanctionId == null) {
            return;
        }

        adminNotificationRepository.findById(notificationId).ifPresent(notification -> {
            if (!RELEASE_REQUEST_NOTIFICATION_TYPE.equals(notification.getNotificationType())) {
                return;
            }
            Long payloadSanctionId = toLong(parsePayload(notification.getPayloadJson()).get("sanctionId"));
            if (!sanctionId.equals(payloadSanctionId)) {
                return;
            }
            if (!notification.isReadYn()) {
                notification.setReadYn(true);
                adminNotificationRepository.save(notification);
            }
        });
    }

    private void notifySanctionReleased(AdminSanction sanction, Member actor) {
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(Map.of(
                    "sanctionId", sanction.getSanctionId(),
                    "targetMemberId", sanction.getTargetMember().getMemberId(),
                    "releasedByMemberId", actor.getMemberId()
            ));
        } catch (Exception e) {
            payloadJson = "{\"sanctionId\":" + sanction.getSanctionId() + "}";
        }

        adminNotificationService.createNotification(
                RELEASED_NOTIFICATION_TYPE,
                "MEDIUM",
                "Member sanction released",
                "Sanction target: " + sanction.getTargetMember().getEmail()
                        + ", released by: " + actor.getEmail()
                        + ", reason: " + sanction.getReleaseReason(),
                "/app/admin/anomalies",
                payloadJson
        );
    }

    private int safeSize(int size) {
        return Math.min(Math.max(1, size), PAGE_SIZE_MAX);
    }

    private void recordPublicReleaseRequestAttempt(String email, String clientIp) {
        String emailKey = normalizeRateLimitToken(email);
        String ipKey = normalizeClientIp(clientIp);
        ensureWindowAllowance(RELEASE_REQUEST_EMAIL_HOURLY_KEY_PREFIX + emailKey, maxReleaseRequestsPerEmailPerHour);
        ensureWindowAllowance(RELEASE_REQUEST_IP_HOURLY_KEY_PREFIX + ipKey, maxReleaseRequestsPerIpPerHour);
        incrementWithTtl(RELEASE_REQUEST_EMAIL_HOURLY_KEY_PREFIX + emailKey, Duration.ofHours(1));
        incrementWithTtl(RELEASE_REQUEST_IP_HOURLY_KEY_PREFIX + ipKey, Duration.ofHours(1));
    }

    private void ensureWindowAllowance(String key, long maxAllowed) {
        String currentValue = redisTemplate.opsForValue().get(key);
        long currentCount = currentValue == null ? 0L : Long.parseLong(currentValue);
        if (currentCount >= maxAllowed) {
            throw new BusinessLogicException(ExceptionCode.PUBLIC_REQUEST_RATE_LIMITED);
        }
    }

    private void incrementWithTtl(String key, Duration ttl) {
        Long updated = redisTemplate.opsForValue().increment(key);
        if (updated != null && updated == 1L) {
            redisTemplate.expire(key, ttl);
        }
    }

    private String normalizeRateLimitToken(String value) {
        if (value == null || value.isBlank()) {
            return "unknown";
        }
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeClientIp(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            return "unknown";
        }
        return clientIp.trim();
    }

    private AdminSanctionDto.ReleaseRequestCreateResponse releaseRequestAcceptedResponse(String email) {
        return new AdminSanctionDto.ReleaseRequestCreateResponse(
                true,
                email,
                LocalDateTime.now(),
                RELEASE_REQUEST_ACCEPTED_MESSAGE
        );
    }
}
