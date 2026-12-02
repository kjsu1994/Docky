package community.admin.report.service;

import community.admin.notification.service.AdminNotificationService;
import community.admin.report.dto.ReportDto;
import community.admin.report.entity.ContentReport;
import community.admin.report.repository.ContentReportRepository;
import community.board.entity.Board;
import community.board.service.BoardService;
import community.comment.service.CommentService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.notification.service.MemberNotificationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportServiceTest {

    @Test
    void createReportNormalizesTextAndCreatesStandardOpenReport() {
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        MemberService memberService = mock(MemberService.class);
        BoardService boardService = mock(BoardService.class);
        AdminNotificationService notificationService = mock(AdminNotificationService.class);
        MemberNotificationService memberNotificationService = mock(MemberNotificationService.class);
        ReportService reportService = new ReportService(
                reportRepository,
                memberService,
                boardService,
                mock(CommentService.class),
                notificationService,
                memberNotificationService,
                mock(ReportSubmissionRateLimiter.class)
        );
        Member reporter = member(3L);
        when(memberService.loginMemberFindByToken()).thenReturn(reporter);
        when(boardService.findBoard(7L)).thenReturn(new Board());
        when(reportRepository.save(any(ContentReport.class))).thenAnswer(invocation -> {
            ContentReport report = invocation.getArgument(0);
            report.setReportId(99L);
            return report;
        });
        ReportDto.CreateRequest request = createRequest(" board ", 7L, "  스팸  ", "  반복 홍보  ");

        ReportDto.Response response = reportService.createReport(request);

        assertThat(response.getReportId()).isEqualTo(99L);
        assertThat(response.getTargetType()).isEqualTo("BOARD");
        assertThat(response.getReason()).isEqualTo("스팸");
        assertThat(response.getDetail()).isEqualTo("반복 홍보");
        ArgumentCaptor<ContentReport> reportCaptor = ArgumentCaptor.forClass(ContentReport.class);
        verify(reportRepository).save(reportCaptor.capture());
        assertThat(reportCaptor.getValue().getReporter()).isSameAs(reporter);
        assertThat(reportCaptor.getValue().getReportStatus()).isEqualTo(ContentReport.ReportStatus.OPEN);
        verify(notificationService).createNotification(
                eq("REPORT_CREATED"),
                eq("HIGH"),
                eq("새 신고가 접수되었습니다"),
                any(String.class),
                eq("/app/admin/anomalies"),
                eq("{\"reportId\":99}")
        );
        verify(memberNotificationService).createNotification(
                eq(3L),
                eq("REPORT"),
                eq("INFO"),
                eq("신고가 접수되었습니다"),
                eq("현재 상태: 접수"),
                eq("/app/support"),
                eq("{\"reportId\":99,\"status\":\"OPEN\"}")
        );
    }

    @Test
    void createReportRejectsDuplicateOpenReportWithStandardException() {
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        MemberService memberService = mock(MemberService.class);
        BoardService boardService = mock(BoardService.class);
        ReportService reportService = new ReportService(
                reportRepository,
                memberService,
                boardService,
                mock(CommentService.class),
                mock(AdminNotificationService.class),
                mock(MemberNotificationService.class),
                mock(ReportSubmissionRateLimiter.class)
        );
        when(memberService.loginMemberFindByToken()).thenReturn(member(3L));
        when(boardService.findBoard(7L)).thenReturn(new Board());
        when(reportRepository.existsByReporterMemberIdAndTargetTypeAndTargetIdAndReportStatus(
                3L,
                ContentReport.ReportTargetType.BOARD,
                7L,
                ContentReport.ReportStatus.OPEN
        )).thenReturn(true);

        assertThatThrownBy(() -> reportService.createReport(createRequest("BOARD", 7L, "스팸", null)))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.CONTENT_REPORT_EXISTS));
    }

    @Test
    void createReportRateLimitRunsBeforeTargetLookupOrSave() {
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        MemberService memberService = mock(MemberService.class);
        BoardService boardService = mock(BoardService.class);
        ReportSubmissionRateLimiter rateLimiter = mock(ReportSubmissionRateLimiter.class);
        ReportService reportService = new ReportService(
                reportRepository,
                memberService,
                boardService,
                mock(CommentService.class),
                mock(AdminNotificationService.class),
                mock(MemberNotificationService.class),
                rateLimiter
        );
        when(memberService.loginMemberFindByToken()).thenReturn(member(3L));
        doThrow(new BusinessLogicException(ExceptionCode.PUBLIC_REQUEST_RATE_LIMITED))
                .when(rateLimiter).recordAndAssertAllowed(3L);

        assertThatThrownBy(() -> reportService.createReport(createRequest("BOARD", 7L, "?ㅽ뙵", null)))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.PUBLIC_REQUEST_RATE_LIMITED));

        verify(boardService, never()).findBoard(anyLong());
        verify(reportRepository, never()).save(any(ContentReport.class));
    }

    @Test
    void createReportRejectsInvalidTargetTypeWithStandardException() {
        ReportService reportService = new ReportService(
                mock(ContentReportRepository.class),
                mock(MemberService.class),
                mock(BoardService.class),
                mock(CommentService.class),
                mock(AdminNotificationService.class),
                mock(MemberNotificationService.class),
                mock(ReportSubmissionRateLimiter.class)
        );

        assertThatThrownBy(() -> reportService.createReport(createRequest("UNKNOWN", 7L, "스팸", null)))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
    }

    @Test
    void createReportRejectsInvalidTargetIdWithStandardException() {
        ReportService reportService = new ReportService(
                mock(ContentReportRepository.class),
                mock(MemberService.class),
                mock(BoardService.class),
                mock(CommentService.class),
                mock(AdminNotificationService.class),
                mock(MemberNotificationService.class),
                mock(ReportSubmissionRateLimiter.class)
        );

        assertThatThrownBy(() -> reportService.createReport(createRequest("BOARD", 0L, "스팸", null)))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
    }

    @Test
    void createReportRejectsBlankReasonWithStandardException() {
        ReportService reportService = new ReportService(
                mock(ContentReportRepository.class),
                mock(MemberService.class),
                mock(BoardService.class),
                mock(CommentService.class),
                mock(AdminNotificationService.class),
                mock(MemberNotificationService.class),
                mock(ReportSubmissionRateLimiter.class)
        );

        assertThatThrownBy(() -> reportService.createReport(createRequest("BOARD", 7L, "   ", null)))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
    }

    @Test
    void getAdminReportsRejectsInvalidStatusWithStandardException() {
        ReportService reportService = new ReportService(
                mock(ContentReportRepository.class),
                mock(MemberService.class),
                mock(BoardService.class),
                mock(CommentService.class),
                mock(AdminNotificationService.class),
                mock(MemberNotificationService.class),
                mock(ReportSubmissionRateLimiter.class)
        );

        assertThatThrownBy(() -> reportService.getAdminReports("UNKNOWN", 1, 20))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
    }

    @Test
    void getAdminReportDetailRejectsMissingReportWithStandardException() {
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        when(reportRepository.findByReportId(99L)).thenReturn(Optional.empty());
        ReportService reportService = new ReportService(
                reportRepository,
                mock(MemberService.class),
                mock(BoardService.class),
                mock(CommentService.class),
                mock(AdminNotificationService.class),
                mock(MemberNotificationService.class),
                mock(ReportSubmissionRateLimiter.class)
        );

        assertThatThrownBy(() -> reportService.getAdminReportDetail(99L))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.CONTENT_REPORT_NOT_FOUND));
    }

    @Test
    void getMyReportsKeepsPageSizeClamp() {
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        MemberService memberService = mock(MemberService.class);
        when(memberService.loginMemberFindByToken()).thenReturn(member(3L));
        when(reportRepository.findByReporterMemberIdOrderByCreatedAtDescReportIdDesc(eq(3L), any(Pageable.class))).thenReturn(Page.empty());
        ReportService reportService = new ReportService(
                reportRepository,
                memberService,
                mock(BoardService.class),
                mock(CommentService.class),
                mock(AdminNotificationService.class),
                mock(MemberNotificationService.class),
                mock(ReportSubmissionRateLimiter.class)
        );

        ReportDto.PageResponse response = reportService.getMyReports(-10, 500);

        assertThat(response.getPage()).isEqualTo(1);
        assertThat(response.getSize()).isEqualTo(50);
    }

    @Test
    void getMyReportsCanFilterByStatus() {
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        MemberService memberService = mock(MemberService.class);
        when(memberService.loginMemberFindByToken()).thenReturn(member(3L));
        when(reportRepository.findByReporterMemberIdAndReportStatusOrderByCreatedAtDescReportIdDesc(
                eq(3L),
                eq(ContentReport.ReportStatus.RESOLVED),
                any(Pageable.class)
        )).thenReturn(Page.empty());
        ReportService reportService = new ReportService(
                reportRepository,
                memberService,
                mock(BoardService.class),
                mock(CommentService.class),
                mock(AdminNotificationService.class),
                mock(MemberNotificationService.class),
                mock(ReportSubmissionRateLimiter.class)
        );

        ReportDto.PageResponse response = reportService.getMyReports("resolved", 1, 20);

        assertThat(response.getPage()).isEqualTo(1);
        assertThat(response.getSize()).isEqualTo(20);
        verify(reportRepository).findByReporterMemberIdAndReportStatusOrderByCreatedAtDescReportIdDesc(
                eq(3L),
                eq(ContentReport.ReportStatus.RESOLVED),
                any(Pageable.class)
        );
    }

    @Test
    void updateAdminReportCreatesMemberStatusNotification() {
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        MemberService memberService = mock(MemberService.class);
        MemberNotificationService memberNotificationService = mock(MemberNotificationService.class);
        ContentReport report = report(44L, member(3L), ContentReport.ReportStatus.OPEN);
        when(memberService.loginMemberFindByToken()).thenReturn(member(9L));
        when(reportRepository.findByReportId(44L)).thenReturn(Optional.of(report));
        when(reportRepository.save(any(ContentReport.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ReportService reportService = new ReportService(
                reportRepository,
                memberService,
                mock(BoardService.class),
                mock(CommentService.class),
                mock(AdminNotificationService.class),
                memberNotificationService,
                mock(ReportSubmissionRateLimiter.class)
        );
        ReportDto.AdminUpdateRequest request = new ReportDto.AdminUpdateRequest();
        request.setReportStatus("RESOLVED");
        request.setAdminNote("처리했습니다");

        ReportDto.Response response = reportService.updateAdminReport(44L, request);

        assertThat(response.getReportStatus()).isEqualTo("RESOLVED");
        assertThat(response.getAdminNote()).isEqualTo("처리했습니다");
        verify(memberNotificationService).createNotification(
                eq(3L),
                eq("REPORT_STATUS"),
                eq("INFO"),
                eq("신고 상태가 변경되었습니다"),
                eq("현재 상태: 처리 완료"),
                eq("/app/support"),
                eq("{\"reportId\":44,\"status\":\"RESOLVED\"}")
        );
    }

    @Test
    void updateAdminReportRejectsChangingTerminalReportStatus() {
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        MemberService memberService = mock(MemberService.class);
        ContentReport report = report(44L, member(3L), ContentReport.ReportStatus.RESOLVED);
        when(memberService.loginMemberFindByToken()).thenReturn(member(9L));
        when(reportRepository.findByReportId(44L)).thenReturn(Optional.of(report));
        ReportService reportService = new ReportService(
                reportRepository,
                memberService,
                mock(BoardService.class),
                mock(CommentService.class),
                mock(AdminNotificationService.class),
                mock(MemberNotificationService.class),
                mock(ReportSubmissionRateLimiter.class)
        );
        ReportDto.AdminUpdateRequest request = new ReportDto.AdminUpdateRequest();
        request.setReportStatus("REJECTED");
        request.setAdminNote("changed");

        assertThatThrownBy(() -> reportService.updateAdminReport(44L, request))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
        verify(reportRepository, never()).save(any(ContentReport.class));
    }

    @Test
    void updateAdminReportNoopsDuplicateStatusAndNote() {
        ContentReportRepository reportRepository = mock(ContentReportRepository.class);
        MemberService memberService = mock(MemberService.class);
        AdminNotificationService adminNotificationService = mock(AdminNotificationService.class);
        MemberNotificationService memberNotificationService = mock(MemberNotificationService.class);
        ContentReport report = report(44L, member(3L), ContentReport.ReportStatus.RESOLVED);
        report.setAdminNote("done");
        report.setHandledBy("previous-admin@test.com");
        report.setHandledAt(java.time.LocalDateTime.now().minusHours(1));
        when(memberService.loginMemberFindByToken()).thenReturn(member(9L));
        when(reportRepository.findByReportId(44L)).thenReturn(Optional.of(report));
        ReportService reportService = new ReportService(
                reportRepository,
                memberService,
                mock(BoardService.class),
                mock(CommentService.class),
                adminNotificationService,
                memberNotificationService,
                mock(ReportSubmissionRateLimiter.class)
        );
        ReportDto.AdminUpdateRequest request = new ReportDto.AdminUpdateRequest();
        request.setReportStatus("RESOLVED");
        request.setAdminNote("done");

        ReportDto.Response response = reportService.updateAdminReport(44L, request);

        assertThat(response.getReportStatus()).isEqualTo("RESOLVED");
        assertThat(response.getAdminNote()).isEqualTo("done");
        assertThat(response.getHandledBy()).isEqualTo("previous-admin@test.com");
        verify(reportRepository, never()).save(any(ContentReport.class));
        verify(adminNotificationService, never()).createNotification(
                any(String.class), any(String.class), any(String.class), any(String.class), any(String.class), any(String.class)
        );
        verify(memberNotificationService, never()).createNotification(
                anyLong(), any(String.class), any(String.class), any(String.class), any(String.class), any(String.class), any(String.class)
        );
    }

    private ReportDto.CreateRequest createRequest(String targetType, Long targetId, String reason, String detail) {
        ReportDto.CreateRequest request = new ReportDto.CreateRequest();
        request.setTargetType(targetType);
        request.setTargetId(targetId);
        request.setReason(reason);
        request.setDetail(detail);
        return request;
    }

    private ContentReport report(long reportId, Member reporter, ContentReport.ReportStatus status) {
        ContentReport report = new ContentReport();
        report.setReportId(reportId);
        report.setReporter(reporter);
        report.setTargetType(ContentReport.ReportTargetType.BOARD);
        report.setTargetId(7L);
        report.setReason("스팸");
        report.setReportStatus(status);
        return report;
    }

    private Member member(long memberId) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setEmail("member" + memberId + "@test.com");
        return member;
    }
}
