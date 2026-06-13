package community.admin.pagination;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.banner.dto.AdminBannerDto;
import community.admin.banner.entity.AdminBanner;
import community.admin.banner.repository.AdminBannerEventRepository;
import community.admin.banner.repository.AdminBannerRepository;
import community.admin.banner.service.AdminBannerService;
import community.admin.moderation.dto.AdminModerationDto;
import community.admin.moderation.repository.AdminModerationActionRepository;
import community.admin.moderation.service.AdminModerationService;
import community.admin.notification.repository.AdminNotificationRepository;
import community.admin.notification.service.AdminNotificationService;
import community.admin.report.dto.ReportDto;
import community.admin.report.repository.ContentReportRepository;
import community.admin.report.service.ReportService;
import community.admin.role.dto.AdminRoleDto;
import community.admin.role.repository.AdminRoleAuditRepository;
import community.admin.role.service.AdminRoleService;
import community.admin.sanction.dto.AdminSanctionDto;
import community.admin.sanction.repository.AdminSanctionRepository;
import community.admin.sanction.service.AdminSanctionService;
import community.board.repository.BoardRepository;
import community.board.service.BoardService;
import community.comment.repository.CommentRepository;
import community.member.repository.MemberRepository;
import community.member.service.MemberService;
import community.stats.admin.AdminAnomalyDto;
import community.stats.admin.AdminAnomalyService;
import community.stats.repository.AnomalyActionLogRepository;
import community.stats.repository.AnomalyIncidentRepository;
import community.stats.repository.AnomalyRuleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.redis.core.RedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class AdminListPageSizeTest {

    @Test
    void moderationListsClampManualPageSizes() {
        BoardRepository boardRepository = mock(BoardRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        AdminModerationService service = new AdminModerationService(
                boardRepository,
                commentRepository,
                mock(MemberRepository.class),
                mock(AdminModerationActionRepository.class),
                mock(AdminNotificationService.class),
                mock(BoardService.class)
        );
        when(boardRepository.findAllByOrderByCreatedAtDescBoardIdDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(commentRepository.findAllByOrderByCreatedAtDescCommentIdDesc(any(Pageable.class))).thenReturn(Page.empty());

        AdminModerationDto.PageResponse<?> boardResponse = service.getBoards(null, -5, 500);
        AdminModerationDto.PageResponse<?> commentResponse = service.getComments(null, -5, 500);

        verify(boardRepository).findAllByOrderByCreatedAtDescBoardIdDesc(argThat(AdminListPageSizeTest::firstPageOfFifty));
        verify(commentRepository).findAllByOrderByCreatedAtDescCommentIdDesc(argThat(AdminListPageSizeTest::firstPageOfFifty));
        assertThat(boardResponse.getPage()).isEqualTo(1);
        assertThat(boardResponse.getSize()).isEqualTo(50);
        assertThat(commentResponse.getPage()).isEqualTo(1);
        assertThat(commentResponse.getSize()).isEqualTo(50);
    }

    @Test
    void reportListsClampManualPageSizes() {
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        ReportService service = new ReportService(
                reportRepository,
                mock(MemberService.class),
                mock(community.board.service.BoardService.class),
                mock(community.comment.service.CommentService.class),
                mock(AdminNotificationService.class),
                mock(community.notification.service.MemberNotificationService.class),
                mock(community.admin.report.service.ReportSubmissionRateLimiter.class)
        );
        when(reportRepository.findAllByOrderByCreatedAtDescReportIdDesc(any(Pageable.class))).thenReturn(Page.empty());

        ReportDto.PageResponse response = service.getAdminReports(null, -5, 500);

        verify(reportRepository).findAllByOrderByCreatedAtDescReportIdDesc(argThat(AdminListPageSizeTest::firstPageOfFifty));
        assertThat(response.getPage()).isEqualTo(1);
        assertThat(response.getSize()).isEqualTo(50);
    }

    @Test
    void sanctionListsClampManualPageSizes() {
        AdminSanctionRepository sanctionRepository = mock(AdminSanctionRepository.class);
        AdminSanctionService service = new AdminSanctionService(
                sanctionRepository,
                mock(MemberRepository.class),
                mock(AdminNotificationService.class),
                mock(AdminNotificationRepository.class),
                new ObjectMapper(),
                mock(RedisTemplate.class)
        );
        when(sanctionRepository.findAllByOrderByCreatedAtDescSanctionIdDesc(any(Pageable.class))).thenReturn(Page.empty());

        AdminSanctionDto.PageResponse response = service.getSanctions(null, -5, 500);

        verify(sanctionRepository).findAllByOrderByCreatedAtDescSanctionIdDesc(argThat(AdminListPageSizeTest::firstPageOfFifty));
        assertThat(response.getPage()).isEqualTo(1);
        assertThat(response.getSize()).isEqualTo(50);
    }

    @Test
    void roleListsClampManualPageSizes() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdminRoleService service = new AdminRoleService(
                memberRepository,
                mock(MemberService.class),
                mock(AdminRoleAuditRepository.class),
                mock(AdminNotificationService.class)
        );
        when(memberRepository.findAll(any(Pageable.class))).thenReturn(Page.empty());

        AdminRoleDto.RoleMemberPageResponse response = service.getRoleMembers(null, -5, 500);

        verify(memberRepository).findAll(org.mockito.ArgumentMatchers.<Pageable>argThat(AdminListPageSizeTest::firstPageOfFiftyWithMemberIdSort));
        assertThat(response.getPage()).isEqualTo(1);
        assertThat(response.getSize()).isEqualTo(50);
    }

    @Test
    void bannerListsClampManualPageSizes() {
        AdminBannerRepository bannerRepository = mock(AdminBannerRepository.class);
        AdminBannerService service = new AdminBannerService(
                bannerRepository,
                mock(AdminBannerEventRepository.class),
                mock(MemberRepository.class)
        );
        when(bannerRepository.searchAdminPage(any(), any(), any(), any(Pageable.class))).thenReturn(Page.empty());

        AdminBannerDto.PageResponse response = service.getAdminBanners(null, null, null, -5, 500);

        verify(bannerRepository).searchAdminPage(any(), any(), any(), argThat(AdminListPageSizeTest::firstPageOfFifty));
        assertThat(response.getPage()).isEqualTo(1);
        assertThat(response.getSize()).isEqualTo(50);
    }

    @Test
    void anomalyIncidentListsClampManualPageSizes() {
        AnomalyIncidentRepository incidentRepository = mock(AnomalyIncidentRepository.class);
        AdminAnomalyService service = new AdminAnomalyService(
                incidentRepository,
                mock(AnomalyRuleRepository.class),
                mock(AnomalyActionLogRepository.class),
                mock(RedisTemplate.class),
                mock(AdminNotificationService.class)
        );
        when(incidentRepository.findAllByOrderByCreatedAtDescIncidentIdDesc(any(Pageable.class))).thenReturn(Page.empty());

        AdminAnomalyDto.IncidentListResponse response = service.getIncidents(null, -5, 500);

        verify(incidentRepository).findAllByOrderByCreatedAtDescIncidentIdDesc(argThat(AdminListPageSizeTest::firstPageOfFifty));
        assertThat(response.getPage()).isEqualTo(1);
        assertThat(response.getSize()).isEqualTo(50);
    }

    @Test
    void notificationListsClampManualPageSizes() {
        AdminNotificationRepository notificationRepository = mock(AdminNotificationRepository.class);
        AdminNotificationService service = new AdminNotificationService(notificationRepository);
        when(notificationRepository.findAllByOrderByCreatedAtDescNotificationIdDesc(any(Pageable.class))).thenReturn(Page.empty());
        when(notificationRepository.countByReadYn(false)).thenReturn(0L);

        community.admin.notification.dto.AdminNotificationDto.PageResponse response =
                service.getNotifications(null, -5, 500);

        verify(notificationRepository).findAllByOrderByCreatedAtDescNotificationIdDesc(argThat(AdminListPageSizeTest::firstPageOfFifty));
        assertThat(response.getPage()).isEqualTo(1);
        assertThat(response.getSize()).isEqualTo(50);
    }

    private static boolean firstPageOfFifty(Pageable pageable) {
        return pageable != null && pageable.getPageNumber() == 0 && pageable.getPageSize() == 50;
    }

    private static boolean firstPageOfFiftyWithMemberIdSort(Pageable pageable) {
        Sort.Order memberIdOrder = pageable == null ? null : pageable.getSort().getOrderFor("memberId");
        return firstPageOfFifty(pageable)
                && memberIdOrder != null
                && memberIdOrder.getDirection() == Sort.Direction.DESC;
    }
}
