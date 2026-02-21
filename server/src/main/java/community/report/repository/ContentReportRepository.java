package community.report.repository;

import community.report.entity.ContentReport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContentReportRepository extends JpaRepository<ContentReport, Long> {
    Page<ContentReport> findByReporterMemberIdOrderByCreatedAtDesc(long reporterMemberId, Pageable pageable);
    Page<ContentReport> findByReportStatusOrderByCreatedAtDesc(ContentReport.ReportStatus reportStatus, Pageable pageable);
    Page<ContentReport> findAllByOrderByCreatedAtDesc(Pageable pageable);
    boolean existsByReporterMemberIdAndTargetTypeAndTargetIdAndReportStatus(long reporterMemberId,
                                                                             ContentReport.ReportTargetType targetType,
                                                                             long targetId,
                                                                             ContentReport.ReportStatus reportStatus);
    Page<ContentReport> findByHandledAtIsNotNullOrderByHandledAtDesc(Pageable pageable);
}
