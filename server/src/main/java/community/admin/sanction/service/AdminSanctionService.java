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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminSanctionService {

    private final AdminSanctionRepository adminSanctionRepository;
    private final MemberRepository memberRepository;
    private final AdminNotificationService adminNotificationService;
    private final AdminNotificationRepository adminNotificationRepository;
    private final ObjectMapper objectMapper;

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
                "member=" + target.getEmail() + ", reason=" + request.getReason(),
                "/app/admin/anomalies",
                "{\"sanctionId\":" + saved.getSanctionId() + "}"
        );

        return toResponse(saved);
    }

    public AdminSanctionDto.Response releaseSanction(long sanctionId, AdminSanctionDto.ReleaseRequest request) {
        Member actor = findLoginMember();
        AdminSanction sanction = adminSanctionRepository.findById(sanctionId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.NOT_ACCEPTABLE));

        sanction.setSanctionStatus(AdminSanction.SanctionStatus.RELEASED);
        sanction.setReleaseReason(request.getReason());
        sanction.setReleasedByMemberId(actor.getMemberId());
        sanction.setReleasedByEmail(actor.getEmail());
        sanction.setReleasedAt(LocalDateTime.now());

        AdminSanction saved = adminSanctionRepository.save(sanction);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public AdminSanctionDto.PageResponse getSanctions(String status, int page, int size) {
        int normalizedPage = Math.max(1, page);
        int normalizedSize = Math.max(1, size);

        if ("ACTIVE".equalsIgnoreCase(status)) {
            return getActiveSanctionsDeduplicated(normalizedPage, normalizedSize);
        }

        Pageable pageable = PageRequest.of(Math.max(0, normalizedPage - 1), normalizedSize);
        Page<AdminSanction> result;
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            result = adminSanctionRepository.findAllByOrderByCreatedAtDesc(pageable);
        } else {
            result = adminSanctionRepository.findBySanctionStatusOrderByCreatedAtDesc(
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
        return adminSanctionRepository.findTopByTargetMemberMemberIdAndSanctionStatusOrderByCreatedAtDesc(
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
        String email = request.getEmail() == null ? "" : request.getEmail().trim();
        Member target = memberRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));

        AdminSanctionDto.ActiveInfoResponse activeSanction = getActiveSanctionInfoByMemberId(target.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.NOT_ACCEPTABLE));

        String requestReason = request.getRequestReason() == null ? "" : request.getRequestReason().trim();
        String message = "member=" + target.getEmail()
                + ", sanctionId=" + activeSanction.getSanctionId()
                + ", sanctionReason=" + activeSanction.getReason()
                + ", requestReason=" + (requestReason.isBlank() ? "(empty)" : requestReason);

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
                "MEMBER_SANCTION_RELEASE_REQUESTED",
                "MEDIUM",
                "Sanction release request",
                message,
                "/app/admin/anomalies",
                payloadJson
        );

        return new AdminSanctionDto.ReleaseRequestCreateResponse(
                true,
                target.getEmail(),
                LocalDateTime.now(),
                "Release request submitted"
        );
    }

    @Transactional(readOnly = true)
    public AdminSanctionDto.ReleaseRequestPageResponse getPendingReleaseRequests(int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page - 1), size);
        Page<AdminNotification> result = adminNotificationRepository.findByNotificationTypeAndReadYnOrderByCreatedAtDesc(
                "MEMBER_SANCTION_RELEASE_REQUESTED",
                false,
                pageable
        );

        List<AdminSanctionDto.ReleaseRequestItemResponse> items = result.getContent().stream()
                .map(this::toReleaseRequestItem)
                .collect(Collectors.toList());

        return new AdminSanctionDto.ReleaseRequestPageResponse(items, page, size, result.getTotalElements(), result.getTotalPages());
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
        List<AdminSanction> candidates = adminSanctionRepository.findBySanctionStatusOrderByCreatedAtDesc(
                AdminSanction.SanctionStatus.ACTIVE
        );

        // Keep only currently active sanctions and one latest sanction per member.
        Map<Long, AdminSanction> latestByMember = new LinkedHashMap<>();
        for (AdminSanction sanction : candidates) {
            if (!isCurrentlyActive(sanction, now)) continue;
            Long memberId = sanction.getTargetMember() == null ? null : sanction.getTargetMember().getMemberId();
            if (memberId == null) continue;
            latestByMember.putIfAbsent(memberId, sanction);
        }

        List<AdminSanction> deduplicated = new ArrayList<>(latestByMember.values());
        int totalElements = deduplicated.size();
        int fromIndex = Math.min((page - 1) * size, totalElements);
        int toIndex = Math.min(fromIndex + size, totalElements);
        List<AdminSanctionDto.Response> items = deduplicated.subList(fromIndex, toIndex).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);

        return new AdminSanctionDto.PageResponse(items, page, size, totalElements, totalPages);
    }

    private boolean isCurrentlyActive(AdminSanction sanction, LocalDateTime now) {
        if (sanction.getStartsAt() != null && sanction.getStartsAt().isAfter(now)) return false;
        return sanction.getEndsAt() == null || !sanction.getEndsAt().isBefore(now);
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
}
