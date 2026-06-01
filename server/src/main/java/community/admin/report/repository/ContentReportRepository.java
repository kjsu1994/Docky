package community.admin.report.repository;

import community.admin.report.entity.ContentReport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ContentReportRepository extends JpaRepository<ContentReport, Long> {
    Page<ContentReport> findByReporterMemberIdOrderByCreatedAtDesc(long reporterMemberId, Pageable pageable);
    Page<ContentReport> findByReportStatusOrderByCreatedAtDesc(ContentReport.ReportStatus reportStatus, Pageable pageable);
    Page<ContentReport> findAllByOrderByCreatedAtDesc(Pageable pageable);
    @Query("select r from ContentReport r " +
            "where r.targetType = :targetType " +
            "and r.targetId in (" +
            "  select b.boardId from Board b " +
            "  where b.member.memberId = :memberId" +
            ") " +
            "order by r.createdAt desc")
    List<ContentReport> findByTargetTypeAndBoardAuthorMemberIdOrderByCreatedAtDesc(
            @Param("targetType") ContentReport.ReportTargetType targetType,
            @Param("memberId") long memberId,
            Pageable pageable);

    @Query("select r from ContentReport r " +
            "where r.targetType = :targetType " +
            "and r.targetId in (" +
            "  select c.commentId from Comment c " +
            "  where c.member.memberId = :memberId" +
            ") " +
            "order by r.createdAt desc")
    List<ContentReport> findByTargetTypeAndCommentAuthorMemberIdOrderByCreatedAtDesc(
            @Param("targetType") ContentReport.ReportTargetType targetType,
            @Param("memberId") long memberId,
            Pageable pageable);
    boolean existsByReporterMemberIdAndTargetTypeAndTargetIdAndReportStatus(long reporterMemberId,
                                                                             ContentReport.ReportTargetType targetType,
                                                                             long targetId,
                                                                             ContentReport.ReportStatus reportStatus);
    Page<ContentReport> findByHandledAtIsNotNullOrderByHandledAtDesc(Pageable pageable);
}
