package community.admin.report.service;

import community.admin.notification.service.AdminNotificationService;
import community.board.service.BoardService;
import community.comment.service.CommentService;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.admin.report.dto.ReportDto;
import community.admin.report.entity.ContentReport;
import community.admin.report.repository.ContentReportRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.notification.service.MemberNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class ReportService {
    private static final int PAGE_SIZE_MAX = 50;

    private final ContentReportRepository contentReportRepository;
    private final MemberService memberService;
    private final BoardService boardService;
    private final CommentService commentService;
    private final AdminNotificationService adminNotificationService;
    private final MemberNotificationService memberNotificationService;
    private final ReportSubmissionRateLimiter reportSubmissionRateLimiter;

    public ReportDto.Response createReport(ReportDto.CreateRequest request) {
        Member reporter = memberService.loginMemberFindByToken();
        ContentReport.ReportTargetType targetType = parseTargetType(request.getTargetType());
        long targetId = normalizeRequiredId(request.getTargetId());
        String reason = normalizeRequiredText(request.getReason());
        String detail = normalizeText(request.getDetail());

        reportSubmissionRateLimiter.recordAndAssertAllowed(reporter.getMemberId());
        validateTarget(targetType, targetId);

        boolean duplicated = contentReportRepository.existsByReporterMemberIdAndTargetTypeAndTargetIdAndReportStatus(
                reporter.getMemberId(),
                targetType,
                targetId,
                ContentReport.ReportStatus.OPEN
        );
        if (duplicated) {
            throw new BusinessLogicException(ExceptionCode.CONTENT_REPORT_EXISTS);
        }

        ContentReport report = new ContentReport();
        report.setReporter(reporter);
        report.setTargetType(targetType);
        report.setTargetId(targetId);
        report.setReason(reason);
        report.setDetail(detail);
        report.setReportStatus(ContentReport.ReportStatus.OPEN);

        ContentReport saved = contentReportRepository.save(report);

        adminNotificationService.createNotification(
                "REPORT_CREATED",
                "HIGH",
                "새 신고가 접수되었습니다",
                "type=" + targetType + ", targetId=" + targetId + ", reason=" + reason,
                "/app/admin/anomalies",
                "{\"reportId\":" + saved.getReportId() + "}"
        );
        createReportReceivedNotification(saved);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ReportDto.PageResponse getMyReports(int page, int size) {
        return getMyReports("ALL", page, size);
    }

    @Transactional(readOnly = true)
    public ReportDto.PageResponse getMyReports(String status, int page, int size) {
        Member reporter = memberService.loginMemberFindByToken();
        Pageable pageable = pageRequest(page, size);
        Page<ContentReport> reports;
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            reports = contentReportRepository.findByReporterMemberIdOrderByCreatedAtDescReportIdDesc(reporter.getMemberId(), pageable);
        } else {
            reports = contentReportRepository.findByReporterMemberIdAndReportStatusOrderByCreatedAtDescReportIdDesc(
                    reporter.getMemberId(),
                    parseReportStatus(status),
                    pageable
            );
        }
        return toPageResponse(reports, pageable);
    }

    @Transactional(readOnly = true)
    public ReportDto.PageResponse getAdminReports(String status, int page, int size) {
        Pageable pageable = pageRequest(page, size);
        Page<ContentReport> reports;

        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) {
            reports = contentReportRepository.findAllByOrderByCreatedAtDescReportIdDesc(pageable);
        } else {
            ContentReport.ReportStatus reportStatus = parseReportStatus(status);
            reports = contentReportRepository.findByReportStatusOrderByCreatedAtDescReportIdDesc(reportStatus, pageable);
        }

        return toPageResponse(reports, pageable);
    }

    @Transactional(readOnly = true)
    public ReportDto.Response getAdminReportDetail(long reportId) {
        return toResponse(getReportOrThrow(reportId));
    }

    public ReportDto.Response updateAdminReport(long reportId, ReportDto.AdminUpdateRequest request) {
        Member admin = memberService.loginMemberFindByToken();
        ContentReport report = getReportOrThrow(reportId);
        ContentReport.ReportStatus beforeStatus = report.getReportStatus();
        ContentReport.ReportStatus nextStatus = parseReportStatus(request.getReportStatus());
        String nextAdminNote = normalizeText(request.getAdminNote());

        assertReportStatusTransitionAllowed(beforeStatus, nextStatus);
        if (beforeStatus == nextStatus && Objects.equals(report.getAdminNote(), nextAdminNote)) {
            return toResponse(report);
        }

        report.setReportStatus(nextStatus);
        report.setAdminNote(nextAdminNote);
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
        createReportStatusNotification(saved);

        return toResponse(saved);
    }

    private void createReportReceivedNotification(ContentReport report) {
        memberNotificationService.createNotification(
                reporterMemberId(report),
                "REPORT",
                "INFO",
                "신고가 접수되었습니다",
                "현재 상태: " + reportStatusLabel(report.getReportStatus()),
                "/app/support",
                reportPayloadJson(report)
        );
    }

    private void createReportStatusNotification(ContentReport report) {
        memberNotificationService.createNotification(
                reporterMemberId(report),
                "REPORT_STATUS",
                reportNotificationSeverity(report.getReportStatus()),
                "신고 상태가 변경되었습니다",
                "현재 상태: " + reportStatusLabel(report.getReportStatus()),
                "/app/support",
                reportPayloadJson(report)
        );
    }

    private Long reporterMemberId(ContentReport report) {
        return report.getReporter() == null ? null : report.getReporter().getMemberId();
    }

    private String reportPayloadJson(ContentReport report) {
        return "{\"reportId\":" + report.getReportId() + ",\"status\":\"" + report.getReportStatus().name() + "\"}";
    }

    private String reportNotificationSeverity(ContentReport.ReportStatus reportStatus) {
        if (reportStatus == ContentReport.ReportStatus.REJECTED) {
            return "WARNING";
        }
        return "INFO";
    }

    private String reportStatusLabel(ContentReport.ReportStatus reportStatus) {
        if (reportStatus == ContentReport.ReportStatus.IN_REVIEW) {
            return "검토 중";
        }
        if (reportStatus == ContentReport.ReportStatus.RESOLVED) {
            return "처리 완료";
        }
        if (reportStatus == ContentReport.ReportStatus.REJECTED) {
            return "반려";
        }
        return "접수";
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
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    private ContentReport getReportOrThrow(long reportId) {
        return contentReportRepository.findByReportId(reportId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.CONTENT_REPORT_NOT_FOUND));
    }

    private ReportDto.PageResponse toPageResponse(Page<ContentReport> pageData, Pageable pageable) {
        List<ReportDto.Response> items = pageData.getContent().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());

        return new ReportDto.PageResponse(
                items,
                pageable.getPageNumber() + 1,
                pageable.getPageSize(),
                pageData.getTotalElements(),
                pageData.getTotalPages()
        );
    }

    private Pageable pageRequest(int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), PAGE_SIZE_MAX);
        return PageRequest.of(safePage - 1, safeSize);
    }

    private ContentReport.ReportTargetType parseTargetType(String rawTargetType) {
        try {
            return ContentReport.ReportTargetType.valueOf(normalizeRequiredToken(rawTargetType));
        } catch (IllegalArgumentException e) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private ContentReport.ReportStatus parseReportStatus(String rawReportStatus) {
        try {
            return ContentReport.ReportStatus.valueOf(normalizeRequiredToken(rawReportStatus));
        } catch (IllegalArgumentException e) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
    }

    private void assertReportStatusTransitionAllowed(ContentReport.ReportStatus beforeStatus,
                                                     ContentReport.ReportStatus nextStatus) {
        if (beforeStatus == nextStatus) {
            return;
        }
        if (isTerminalReportStatus(beforeStatus)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        if (beforeStatus == ContentReport.ReportStatus.OPEN) {
            if (nextStatus == ContentReport.ReportStatus.IN_REVIEW
                    || nextStatus == ContentReport.ReportStatus.RESOLVED
                    || nextStatus == ContentReport.ReportStatus.REJECTED) {
                return;
            }
        }
        if (beforeStatus == ContentReport.ReportStatus.IN_REVIEW) {
            if (nextStatus == ContentReport.ReportStatus.RESOLVED
                    || nextStatus == ContentReport.ReportStatus.REJECTED) {
                return;
            }
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    private boolean isTerminalReportStatus(ContentReport.ReportStatus status) {
        return status == ContentReport.ReportStatus.RESOLVED
                || status == ContentReport.ReportStatus.REJECTED;
    }

    private String normalizeRequiredToken(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return value.trim().toUpperCase();
    }

    private long normalizeRequiredId(Long value) {
        if (value == null || value <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return value;
    }

    private String normalizeRequiredText(String value) {
        String normalized = normalizeText(value);
        if (normalized == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return normalized;
    }

    private String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isBlank() ? null : trimmed;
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
