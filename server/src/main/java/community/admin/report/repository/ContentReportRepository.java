package community.admin.report.repository;

import community.admin.report.entity.ContentReport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ContentReportRepository extends JpaRepository<ContentReport, Long> {
    Page<ContentReport> findByReporterMemberIdOrderByCreatedAtDesc(long reporterMemberId, Pageable pageable);
    List<ContentReport> findByReporterMemberIdOrderByCreatedAtDesc(long reporterMemberId);
    Page<ContentReport> findByReportStatusOrderByCreatedAtDesc(ContentReport.ReportStatus reportStatus, Pageable pageable);
    Page<ContentReport> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<ContentReport> findByTargetTypeAndTargetIdInOrderByCreatedAtDesc(ContentReport.ReportTargetType targetType, List<Long> targetIds);
    boolean existsByReporterMemberIdAndTargetTypeAndTargetIdAndReportStatus(long reporterMemberId,
                                                                             ContentReport.ReportTargetType targetType,
                                                                             long targetId,
                                                                             ContentReport.ReportStatus reportStatus);
    Page<ContentReport> findByHandledAtIsNotNullOrderByHandledAtDesc(Pageable pageable);
}
