package community.admin.report.repository;

import community.admin.report.entity.ContentReport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ContentReportRepository extends JpaRepository<ContentReport, Long> {
    @EntityGraph(attributePaths = "reporter")
    Page<ContentReport> findByReporterMemberIdOrderByCreatedAtDescReportIdDesc(long reporterMemberId, Pageable pageable);
    @EntityGraph(attributePaths = "reporter")
    Page<ContentReport> findByReporterMemberIdAndReportStatusOrderByCreatedAtDescReportIdDesc(long reporterMemberId,
                                                                                              ContentReport.ReportStatus reportStatus,
                                                                                              Pageable pageable);
    @EntityGraph(attributePaths = "reporter")
    Page<ContentReport> findByReportStatusOrderByCreatedAtDescReportIdDesc(ContentReport.ReportStatus reportStatus, Pageable pageable);
    @EntityGraph(attributePaths = "reporter")
    Page<ContentReport> findAllByOrderByCreatedAtDescReportIdDesc(Pageable pageable);
    @EntityGraph(attributePaths = "reporter")
    Optional<ContentReport> findByReportId(Long reportId);
    @Query("select r from ContentReport r " +
            "where r.targetType = :targetType " +
            "and r.targetId in (" +
            "  select b.boardId from Board b " +
            "  where b.member.memberId = :memberId" +
            ") " +
            "order by r.createdAt desc, r.reportId desc")
    List<ContentReport> findByTargetTypeAndBoardAuthorMemberIdOrderByCreatedAtDescReportIdDesc(
            @Param("targetType") ContentReport.ReportTargetType targetType,
            @Param("memberId") long memberId,
            Pageable pageable);

    @Query("select r from ContentReport r " +
            "where r.targetType = :targetType " +
            "and r.targetId in (" +
            "  select c.commentId from Comment c " +
            "  where c.member.memberId = :memberId" +
            ") " +
            "order by r.createdAt desc, r.reportId desc")
    List<ContentReport> findByTargetTypeAndCommentAuthorMemberIdOrderByCreatedAtDescReportIdDesc(
            @Param("targetType") ContentReport.ReportTargetType targetType,
            @Param("memberId") long memberId,
            Pageable pageable);
    boolean existsByReporterMemberIdAndTargetTypeAndTargetIdAndReportStatus(long reporterMemberId,
                                                                             ContentReport.ReportTargetType targetType,
                                                                             long targetId,
                                                                             ContentReport.ReportStatus reportStatus);
    Page<ContentReport> findByHandledAtIsNotNullOrderByHandledAtDescReportIdDesc(Pageable pageable);

    // ALL 통합 감사 풀 조회에서 불필요한 COUNT(*)를 생략한다.
    @Query("select r from ContentReport r where r.handledAt is not null order by r.handledAt desc, r.reportId desc")
    List<ContentReport> findRecentHandledForAudit(Pageable pageable);
}
