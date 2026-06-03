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
        ReportService reportService = new ReportService(
                reportRepository,
                memberService,
                boardService,
                mock(CommentService.class),
                notificationService,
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
                mock(ReportSubmissionRateLimiter.class)
        );

        ReportDto.PageResponse response = reportService.getMyReports(-10, 500);

        assertThat(response.getPage()).isEqualTo(1);
        assertThat(response.getSize()).isEqualTo(50);
    }

    private ReportDto.CreateRequest createRequest(String targetType, Long targetId, String reason, String detail) {
        ReportDto.CreateRequest request = new ReportDto.CreateRequest();
        request.setTargetType(targetType);
        request.setTargetId(targetId);
        request.setReason(reason);
        request.setDetail(detail);
        return request;
    }

    private Member member(long memberId) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setEmail("member" + memberId + "@test.com");
        return member;
    }
}
