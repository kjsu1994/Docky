package community.admin.audit.service;

import community.admin.moderation.repository.AdminModerationActionRepository;
import community.admin.report.repository.ContentReportRepository;
import community.admin.role.repository.AdminRoleAuditRepository;
import community.admin.sanction.repository.AdminSanctionRepository;
import community.stats.repository.AnomalyActionLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminAuditServiceTest {

    @Test
    void allAuditFeedCapsPerSourcePrefetchForLargeManualPageSizes() {
        AdminRoleAuditRepository roleAuditRepository = mock(AdminRoleAuditRepository.class);
        AdminModerationActionRepository moderationActionRepository = mock(AdminModerationActionRepository.class);
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        AnomalyActionLogRepository anomalyActionLogRepository = mock(AnomalyActionLogRepository.class);
        AdminAuditService service = new AdminAuditService(
                roleAuditRepository,
                moderationActionRepository,
                sanctionRepository,
                reportRepository,
                anomalyActionLogRepository
        );

        when(roleAuditRepository.findAllByOrderByCreatedAtDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(moderationActionRepository.findAllByOrderByCreatedAtDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(sanctionRepository.findAllByOrderByCreatedAtDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(reportRepository.findByHandledAtIsNotNullOrderByHandledAtDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(anomalyActionLogRepository.findAllByOrderByCreatedAtDesc(any(Pageable.class))).thenReturn(Page.empty());

        service.getAudits("ALL", 1, 200);

        verify(roleAuditRepository).findAllByOrderByCreatedAtDesc(argThat(AdminAuditServiceTest::isCappedPoolPage));
        verify(moderationActionRepository).findAllByOrderByCreatedAtDesc(argThat(AdminAuditServiceTest::isCappedPoolPage));
        verify(sanctionRepository).findAllByOrderByCreatedAtDesc(argThat(AdminAuditServiceTest::isCappedPoolPage));
        verify(reportRepository).findByHandledAtIsNotNullOrderByHandledAtDesc(argThat(AdminAuditServiceTest::isCappedPoolPage));
        verify(anomalyActionLogRepository).findAllByOrderByCreatedAtDesc(argThat(AdminAuditServiceTest::isCappedPoolPage));
    }

    private static boolean isCappedPoolPage(Pageable pageable) {
        return pageable != null && pageable.getPageNumber() == 0 && pageable.getPageSize() == 300;
    }
}
