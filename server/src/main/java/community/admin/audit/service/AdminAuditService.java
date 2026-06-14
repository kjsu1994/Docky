package community.admin.audit.service;

import community.admin.audit.dto.AdminAuditDto;
import community.admin.banner.entity.AdminBannerAudit;
import community.admin.banner.repository.AdminBannerAuditRepository;
import community.admin.moderation.entity.AdminModerationAction;
import community.admin.moderation.repository.AdminModerationActionRepository;
import community.admin.notification.entity.AdminNotification;
import community.admin.notification.repository.AdminNotificationRepository;
import community.admin.role.entity.AdminRoleAudit;
import community.admin.role.repository.AdminRoleAuditRepository;
import community.admin.sanction.entity.AdminSanction;
import community.admin.sanction.repository.AdminSanctionRepository;
import community.admin.report.entity.ContentReport;
import community.admin.report.repository.ContentReportRepository;
import community.stats.entity.AnomalyActionLog;
import community.stats.repository.AnomalyActionLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminAuditService {
    private static final int MAX_PAGE_SIZE = 200;
    private static final int MIN_ALL_AUDIT_POOL_PER_TYPE = 60;
    private static final int MAX_ALL_AUDIT_POOL_PER_TYPE = 300;
    private static final int ALL_AUDIT_POOL_MULTIPLIER = 3;
    private static final Comparator<String> NULLS_LAST_TEXT = Comparator.nullsLast(Comparator.naturalOrder());
    private static final Comparator<AdminAuditDto.ItemResponse> AUDIT_ITEM_ORDER =
            Comparator.comparing(AdminAuditDto.ItemResponse::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(AdminAuditDto.ItemResponse::getAuditType, NULLS_LAST_TEXT)
                    .thenComparing(AdminAuditDto.ItemResponse::getActionType, NULLS_LAST_TEXT)
                    .thenComparing(AdminAuditDto.ItemResponse::getActor, NULLS_LAST_TEXT)
                    .thenComparing(AdminAuditDto.ItemResponse::getSummary, NULLS_LAST_TEXT)
                    .thenComparing(AdminAuditDto.ItemResponse::getDetail, NULLS_LAST_TEXT);

    private final AdminRoleAuditRepository adminRoleAuditRepository;
    private final AdminModerationActionRepository adminModerationActionRepository;
    private final AdminSanctionRepository adminSanctionRepository;
    private final ContentReportRepository contentReportRepository;
    private final AnomalyActionLogRepository anomalyActionLogRepository;
    private final AdminNotificationRepository adminNotificationRepository;
    private final AdminBannerAuditRepository adminBannerAuditRepository;

    public AdminAuditDto.PageResponse getAudits(String type, int page, int size) {
        String auditType = type == null ? "ALL" : type.toUpperCase();
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage - 1, safeSize);

        if (!"ALL".equals(auditType)) {
            return getSingleTypeAudits(auditType, pageable, safePage, safeSize);
        }

        int poolSize = Math.min(MAX_ALL_AUDIT_POOL_PER_TYPE, Math.max(MIN_ALL_AUDIT_POOL_PER_TYPE, safeSize * ALL_AUDIT_POOL_MULTIPLIER));
        Pageable poolPageable = PageRequest.of(0, poolSize);
        List<AdminAuditDto.ItemResponse> merged = new ArrayList<>();
        merged.addAll(mapRoleAudits(adminRoleAuditRepository.findAllByOrderByCreatedAtDescRoleAuditIdDesc(poolPageable).getContent()));
        merged.addAll(mapModeration(adminModerationActionRepository.findAllByOrderByCreatedAtDescModerationActionIdDesc(poolPageable).getContent()));
        merged.addAll(mapSanctions(adminSanctionRepository.findAllForAuditOrderByActionAtDesc(poolPageable).getContent()));
        merged.addAll(mapReports(contentReportRepository.findByHandledAtIsNotNullOrderByHandledAtDescReportIdDesc(poolPageable).getContent()));
        merged.addAll(mapAnomaly(anomalyActionLogRepository.findAllByOrderByCreatedAtDescActionLogIdDesc(poolPageable).getContent()));
        merged.addAll(mapAccountRecovery(adminNotificationRepository.findByNotificationTypeOrderByCreatedAtDescNotificationIdDesc("ACCOUNT_RECOVERY", poolPageable).getContent()));
        merged.addAll(mapBanner(adminBannerAuditRepository.findAllByOrderByCreatedAtDescBannerAuditIdDesc(poolPageable).getContent()));

        merged.sort(AUDIT_ITEM_ORDER);
        int fromIndex = Math.min((safePage - 1) * safeSize, merged.size());
        int toIndex = Math.min(fromIndex + safeSize, merged.size());
        List<AdminAuditDto.ItemResponse> items = merged.subList(fromIndex, toIndex);
        int totalPages = (int) Math.ceil((double) merged.size() / safeSize);
        return new AdminAuditDto.PageResponse(items, safePage, safeSize, merged.size(), totalPages);
    }

    private AdminAuditDto.PageResponse getSingleTypeAudits(String auditType, Pageable pageable, int page, int size) {
        switch (auditType) {
            case "ROLE":
                Page<AdminRoleAudit> rolePage = adminRoleAuditRepository.findAllByOrderByCreatedAtDescRoleAuditIdDesc(pageable);
                return new AdminAuditDto.PageResponse(mapRoleAudits(rolePage.getContent()), page, size, rolePage.getTotalElements(), rolePage.getTotalPages());
            case "MODERATION":
                Page<AdminModerationAction> moderationPage = adminModerationActionRepository.findAllByOrderByCreatedAtDescModerationActionIdDesc(pageable);
                return new AdminAuditDto.PageResponse(mapModeration(moderationPage.getContent()), page, size, moderationPage.getTotalElements(), moderationPage.getTotalPages());
            case "SANCTION":
                Page<AdminSanction> sanctionPage = adminSanctionRepository.findAllForAuditOrderByActionAtDesc(pageable);
                return new AdminAuditDto.PageResponse(mapSanctions(sanctionPage.getContent()), page, size, sanctionPage.getTotalElements(), sanctionPage.getTotalPages());
            case "REPORT":
                Page<ContentReport> reportPage = contentReportRepository.findByHandledAtIsNotNullOrderByHandledAtDescReportIdDesc(pageable);
                return new AdminAuditDto.PageResponse(mapReports(reportPage.getContent()), page, size, reportPage.getTotalElements(), reportPage.getTotalPages());
            case "ANOMALY":
                Page<AnomalyActionLog> anomalyPage = anomalyActionLogRepository.findAllByOrderByCreatedAtDescActionLogIdDesc(pageable);
                return new AdminAuditDto.PageResponse(mapAnomaly(anomalyPage.getContent()), page, size, anomalyPage.getTotalElements(), anomalyPage.getTotalPages());
            case "ACCOUNT_RECOVERY":
                Page<AdminNotification> recoveryPage = adminNotificationRepository.findByNotificationTypeOrderByCreatedAtDescNotificationIdDesc("ACCOUNT_RECOVERY", pageable);
                return new AdminAuditDto.PageResponse(mapAccountRecovery(recoveryPage.getContent()), page, size, recoveryPage.getTotalElements(), recoveryPage.getTotalPages());
            case "BANNER":
                Page<AdminBannerAudit> bannerPage = adminBannerAuditRepository.findAllByOrderByCreatedAtDescBannerAuditIdDesc(pageable);
                return new AdminAuditDto.PageResponse(mapBanner(bannerPage.getContent()), page, size, bannerPage.getTotalElements(), bannerPage.getTotalPages());
            default:
                return new AdminAuditDto.PageResponse(List.of(), page, size, 0, 0);
        }
    }

    private List<AdminAuditDto.ItemResponse> mapRoleAudits(List<AdminRoleAudit> rows) {
        return rows.stream()
                .map(row -> new AdminAuditDto.ItemResponse(
                        "ROLE",
                        "ROLE_CHANGED",
                        row.getChangedByEmail(),
                        "member=" + row.getTargetEmail(),
                        row.getBeforeRoles() + " -> " + row.getAfterRoles(),
                        row.getCreatedAt()
                ))
                .collect(Collectors.toList());
    }

    private List<AdminAuditDto.ItemResponse> mapModeration(List<AdminModerationAction> rows) {
        return rows.stream()
                .map(row -> new AdminAuditDto.ItemResponse(
                        "MODERATION",
                        row.getActionType(),
                        row.getActorEmail(),
                        row.getTargetType() + "#" + row.getTargetId(),
                        row.getReason(),
                        row.getCreatedAt()
                ))
                .collect(Collectors.toList());
    }

    private List<AdminAuditDto.ItemResponse> mapSanctions(List<AdminSanction> rows) {
        return rows.stream()
                .map(row -> new AdminAuditDto.ItemResponse(
                        "SANCTION",
                        row.getSanctionStatus().name(),
                        sanctionActor(row),
                        "member=" + row.getTargetMember().getEmail(),
                        sanctionDetail(row),
                        sanctionAuditTime(row)
                ))
                .collect(Collectors.toList());
    }

    private String sanctionActor(AdminSanction row) {
        if (row.getSanctionStatus() == AdminSanction.SanctionStatus.RELEASED && row.getReleasedByEmail() != null) {
            return row.getReleasedByEmail();
        }
        return "(system/admin)";
    }

    private String sanctionDetail(AdminSanction row) {
        if (row.getSanctionStatus() == AdminSanction.SanctionStatus.RELEASED
                && row.getReleaseReason() != null
                && !row.getReleaseReason().isBlank()) {
            return row.getReleaseReason();
        }
        return row.getReason();
    }

    private LocalDateTime sanctionAuditTime(AdminSanction row) {
        if (row.getSanctionStatus() == AdminSanction.SanctionStatus.RELEASED && row.getReleasedAt() != null) {
            return row.getReleasedAt();
        }
        return row.getCreatedAt();
    }

    private List<AdminAuditDto.ItemResponse> mapReports(List<ContentReport> rows) {
        return rows.stream()
                .map(row -> new AdminAuditDto.ItemResponse(
                        "REPORT",
                        row.getReportStatus().name(),
                        row.getHandledBy(),
                        "reportId=" + row.getReportId(),
                        row.getAdminNote(),
                        row.getHandledAt()
                ))
                .collect(Collectors.toList());
    }

    private List<AdminAuditDto.ItemResponse> mapAnomaly(List<AnomalyActionLog> rows) {
        return rows.stream()
                .map(row -> new AdminAuditDto.ItemResponse(
                        "ANOMALY",
                        row.getActionType(),
                        row.getActor(),
                        "incidentId=" + (row.getIncident() == null ? null : row.getIncident().getIncidentId()),
                        row.getDescription(),
                        row.getCreatedAt()
                ))
                .collect(Collectors.toList());
    }

    private List<AdminAuditDto.ItemResponse> mapAccountRecovery(List<AdminNotification> rows) {
        return rows.stream()
                .map(row -> new AdminAuditDto.ItemResponse(
                        "ACCOUNT_RECOVERY",
                        row.getTitle(),
                        "system",
                        row.getNotificationType(),
                        row.getMessage(),
                        row.getCreatedAt()
                ))
                .collect(Collectors.toList());
    }

    private List<AdminAuditDto.ItemResponse> mapBanner(List<AdminBannerAudit> rows) {
        return rows.stream()
                .map(row -> new AdminAuditDto.ItemResponse(
                        "BANNER",
                        row.getActionType(),
                        row.getActorEmail(),
                        "bannerId=" + row.getBannerId() + ", title=" + row.getBannerTitle(),
                        row.getDetail(),
                        row.getCreatedAt()
                ))
                .collect(Collectors.toList());
    }
}
