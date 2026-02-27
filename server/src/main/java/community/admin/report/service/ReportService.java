package community.admin.report.service;

import community.admin.notification.service.AdminNotificationService;
import community.board.service.BoardService;
import community.comment.service.CommentService;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.admin.report.dto.ReportDto;
import community.admin.report.entity.ContentReport;
import community.admin.report.repository.ContentReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class ReportService {

    private final ContentReportRepository contentReportRepository;
    private final MemberService memberService;
    private final BoardService boardService;
    private final CommentService commentService;
    private final AdminNotificationService adminNotificationService;

    public ReportDto.Response createReport(ReportDto.CreateRequest request) {
        Member reporter = memberService.loginMemberFindByToken();
        ContentReport.ReportTargetType targetType = ContentReport.ReportTargetType.valueOf(request.getTargetType().toUpperCase());

        validateTarget(targetType, request.getTargetId());

        boolean duplicated = contentReportRepository.existsByReporterMemberIdAndTargetTypeAndTargetIdAndReportStatus(
                reporter.getMemberId(),
                targetType,
                request.getTargetId(),
                ContentReport.ReportStatus.OPEN
        );
        if (duplicated) {
            throw new IllegalArgumentException("이미 접수된 신고가 있습니다.");
        }

        ContentReport report = new ContentReport();
        report.setReporter(reporter);
        report.setTargetType(targetType);
        report.setTargetId(request.getTargetId());
        report.setReason(request.getReason());
        report.setDetail(request.getDetail());
        report.setReportStatus(ContentReport.ReportStatus.OPEN);

        ContentReport saved = contentReportRepository.save(report);

        adminNotificationService.createNotification(
                "REPORT_CREATED",
                "HIGH",
                "새 신고가 접수되었습니다",
                "type=" + targetType + ", targetId=" + request.getTargetId() + ", reason=" + request.getReason(),
                "/app/admin/anomalies",
                "{\"reportId\":" + saved.getReportId() + "}"
        );

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ReportDto.PageResponse getMyReports(int page, int size) {
        Member reporter = memberService.loginMemberFindByToken();
        Pageable pageable = PageRequest.of(Math.max(0, page - 1), size);
        Page<ContentReport> reports = contentReportRepository.findByReporterMemberIdOrderByCreatedAtDesc(reporter.getMemberId(), pageable);
        return toPageResponse(reports, page, size);
    }

    @Transactional(readOnly = true)
    public ReportDto.PageResponse getAdminReports(String status, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page - 1), size);
        Page<ContentReport> reports;

        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            reports = contentReportRepository.findAllByOrderByCreatedAtDesc(pageable);
        } else {
            ContentReport.ReportStatus reportStatus = ContentReport.ReportStatus.valueOf(status.toUpperCase());
            reports = contentReportRepository.findByReportStatusOrderByCreatedAtDesc(reportStatus, pageable);
        }

        return toPageResponse(reports, page, size);
    }

    @Transactional(readOnly = true)
    public ReportDto.Response getAdminReportDetail(long reportId) {
        return toResponse(getReportOrThrow(reportId));
    }

    public ReportDto.Response updateAdminReport(long reportId, ReportDto.AdminUpdateRequest request) {
        Member admin = memberService.loginMemberFindByToken();
        ContentReport report = getReportOrThrow(reportId);

        report.setReportStatus(ContentReport.ReportStatus.valueOf(request.getReportStatus().toUpperCase()));
        report.setAdminNote(request.getAdminNote());
        report.setHandledBy(admin.getEmail());
        report.setHandledAt(LocalDateTime.now());

        ContentReport saved = contentReportRepository.save(report);

        adminNotificationService.createNotification(
                "REPORT_UPDATED",
                "MEDIUM",
                "신고 상태가 변경되었습니다",
                "reportId=" + saved.getReportId() + ", status=" + saved.getReportStatus(),
                "/app/admin/anomalies",
                "{\"reportId\":" + saved.getReportId() + "}"
        );

        return toResponse(saved);
    }

    private void validateTarget(ContentReport.ReportTargetType targetType, long targetId) {
        if (targetType == ContentReport.ReportTargetType.BOARD) {
            boardService.findBoard(targetId);
            return;
        }
        if (targetType == ContentReport.ReportTargetType.COMMENT) {
            commentService.findComment(targetId);
            return;
        }
        throw new IllegalArgumentException("지원하지 않는 targetType 입니다: " + targetType);
    }

    private ContentReport getReportOrThrow(long reportId) {
        return contentReportRepository.findById(reportId)
                .orElseThrow(() -> new IllegalArgumentException("Report not found: " + reportId));
    }

    private ReportDto.PageResponse toPageResponse(Page<ContentReport> pageData, int page, int size) {
        List<ReportDto.Response> items = pageData.getContent().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());

        return new ReportDto.PageResponse(
                items,
                page,
                size,
                pageData.getTotalElements(),
                pageData.getTotalPages()
        );
    }

    private ReportDto.Response toResponse(ContentReport report) {
        return new ReportDto.Response(
                report.getReportId(),
                report.getReporter() == null ? null : report.getReporter().getMemberId(),
                report.getTargetType().name(),
                report.getTargetId(),
                report.getReason(),
                report.getDetail(),
                report.getReportStatus().name(),
                report.getAdminNote(),
                report.getHandledBy(),
                report.getHandledAt(),
                report.getCreatedAt()
        );
    }
}
