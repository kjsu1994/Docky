package community.admin.audit.service;

import community.admin.audit.dto.AdminAuditDto;
import community.admin.moderation.entity.AdminModerationAction;
import community.admin.moderation.repository.AdminModerationActionRepository;
import community.admin.notification.repository.AdminNotificationRepository;
import community.admin.report.repository.ContentReportRepository;
import community.admin.role.entity.AdminRoleAudit;
import community.admin.role.repository.AdminRoleAuditRepository;
import community.admin.sanction.entity.AdminSanction;
import community.admin.sanction.repository.AdminSanctionRepository;
import community.member.entity.Member;
import community.stats.repository.AnomalyActionLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminAuditServiceTest {

    @Test
    void singleAuditFeedClampsManualPageAndSizeBeforeRepositoryQuery() {
        AdminRoleAuditRepository roleAuditRepository = mock(AdminRoleAuditRepository.class);
        AdminAuditService service = new AdminAuditService(
                roleAuditRepository,
                mock(AdminModerationActionRepository.class),
                mock(AdminSanctionRepository.class),
                mock(ContentReportRepository.class),
                mock(AnomalyActionLogRepository.class),
                mock(AdminNotificationRepository.class)
        );
        when(roleAuditRepository.findAllByOrderByCreatedAtDescRoleAuditIdDesc(any(Pageable.class))).thenReturn(Page.empty());

        community.admin.audit.dto.AdminAuditDto.PageResponse response = service.getAudits("ROLE", -5, 500);

        verify(roleAuditRepository).findAllByOrderByCreatedAtDescRoleAuditIdDesc(argThat(AdminAuditServiceTest::firstPageOfMaxSize));
        assertThat(response.getPage()).isEqualTo(1);
        assertThat(response.getSize()).isEqualTo(200);
    }

    @Test
    void allAuditFeedCapsPerSourcePrefetchForLargeManualPageSizes() {
        AdminRoleAuditRepository roleAuditRepository = mock(AdminRoleAuditRepository.class);
        AdminModerationActionRepository moderationActionRepository = mock(AdminModerationActionRepository.class);
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        AnomalyActionLogRepository anomalyActionLogRepository = mock(AnomalyActionLogRepository.class);
        AdminNotificationRepository notificationRepository = mock(AdminNotificationRepository.class);
        AdminAuditService service = new AdminAuditService(
                roleAuditRepository,
                moderationActionRepository,
                sanctionRepository,
                reportRepository,
                anomalyActionLogRepository,
                notificationRepository
        );

        when(roleAuditRepository.findAllByOrderByCreatedAtDescRoleAuditIdDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(moderationActionRepository.findAllByOrderByCreatedAtDescModerationActionIdDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(sanctionRepository.findAllByOrderByCreatedAtDescSanctionIdDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(reportRepository.findByHandledAtIsNotNullOrderByHandledAtDescReportIdDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(anomalyActionLogRepository.findAllByOrderByCreatedAtDescActionLogIdDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(notificationRepository.findByNotificationTypeOrderByCreatedAtDescNotificationIdDesc(any(), any(Pageable.class))).thenReturn(Page.empty());

        service.getAudits("ALL", 1, 200);

        verify(roleAuditRepository).findAllByOrderByCreatedAtDescRoleAuditIdDesc(argThat(AdminAuditServiceTest::isCappedPoolPage));
        verify(moderationActionRepository).findAllByOrderByCreatedAtDescModerationActionIdDesc(argThat(AdminAuditServiceTest::isCappedPoolPage));
        verify(sanctionRepository).findAllByOrderByCreatedAtDescSanctionIdDesc(argThat(AdminAuditServiceTest::isCappedPoolPage));
        verify(reportRepository).findByHandledAtIsNotNullOrderByHandledAtDescReportIdDesc(argThat(AdminAuditServiceTest::isCappedPoolPage));
        verify(anomalyActionLogRepository).findAllByOrderByCreatedAtDescActionLogIdDesc(argThat(AdminAuditServiceTest::isCappedPoolPage));
        verify(notificationRepository).findByNotificationTypeOrderByCreatedAtDescNotificationIdDesc(
                org.mockito.ArgumentMatchers.eq("ACCOUNT_RECOVERY"),
                argThat(AdminAuditServiceTest::isCappedPoolPage)
        );
    }

    @Test
    void allAuditFeedUsesStableTieBreakersWhenTimestampsMatch() {
        AdminRoleAuditRepository roleAuditRepository = mock(AdminRoleAuditRepository.class);
        AdminModerationActionRepository moderationActionRepository = mock(AdminModerationActionRepository.class);
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        AnomalyActionLogRepository anomalyActionLogRepository = mock(AnomalyActionLogRepository.class);
        AdminNotificationRepository notificationRepository = mock(AdminNotificationRepository.class);
        AdminAuditService service = new AdminAuditService(
                roleAuditRepository,
                moderationActionRepository,
                sanctionRepository,
                reportRepository,
                anomalyActionLogRepository,
                notificationRepository
        );

        LocalDateTime sameTime = LocalDateTime.of(2026, 6, 2, 12, 0);
        when(roleAuditRepository.findAllByOrderByCreatedAtDescRoleAuditIdDesc(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(roleAudit(sameTime))));
        when(moderationActionRepository.findAllByOrderByCreatedAtDescModerationActionIdDesc(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(moderationAction(sameTime))));
        when(sanctionRepository.findAllByOrderByCreatedAtDescSanctionIdDesc(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(sanction(sameTime))));
        when(reportRepository.findByHandledAtIsNotNullOrderByHandledAtDescReportIdDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(anomalyActionLogRepository.findAllByOrderByCreatedAtDescActionLogIdDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(notificationRepository.findByNotificationTypeOrderByCreatedAtDescNotificationIdDesc(any(), any(Pageable.class))).thenReturn(Page.empty());

        AdminAuditDto.PageResponse response = service.getAudits("ALL", 1, 10);

        assertThat(response.getItems())
                .extracting(AdminAuditDto.ItemResponse::getAuditType)
                .containsExactly("MODERATION", "ROLE", "SANCTION");
    }

    private static boolean isCappedPoolPage(Pageable pageable) {
        return pageable != null && pageable.getPageNumber() == 0 && pageable.getPageSize() == 300;
    }

    private static boolean firstPageOfMaxSize(Pageable pageable) {
        return pageable != null && pageable.getPageNumber() == 0 && pageable.getPageSize() == 200;
    }

    private AdminRoleAudit roleAudit(LocalDateTime createdAt) {
        AdminRoleAudit audit = new AdminRoleAudit();
        audit.setChangedByEmail("role-admin@test.com");
        audit.setTargetEmail("target@test.com");
        audit.setBeforeRoles("ROLE_USER");
        audit.setAfterRoles("ROLE_ADMIN,ROLE_USER");
        ReflectionTestUtils.setField(audit, "createdAt", createdAt);
        return audit;
    }

    private AdminModerationAction moderationAction(LocalDateTime createdAt) {
        AdminModerationAction action = new AdminModerationAction();
        action.setActionType("HIDE_BOARD");
        action.setActorEmail("moderator@test.com");
        action.setTargetType("BOARD");
        action.setTargetId(11L);
        action.setReason("policy");
        ReflectionTestUtils.setField(action, "createdAt", createdAt);
        return action;
    }

    private AdminSanction sanction(LocalDateTime createdAt) {
        Member target = new Member();
        target.setEmail("sanctioned@test.com");
        AdminSanction sanction = new AdminSanction();
        sanction.setSanctionStatus(AdminSanction.SanctionStatus.ACTIVE);
        sanction.setTargetMember(target);
        sanction.setReason("abuse");
        ReflectionTestUtils.setField(sanction, "createdAt", createdAt);
        return sanction;
    }
}
