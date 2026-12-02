package community.admin.sanction.repository;

import community.admin.sanction.entity.AdminSanction;
import community.member.entity.Member;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AdminSanctionRepository extends JpaRepository<AdminSanction, Long> {
    @EntityGraph(attributePaths = "targetMember")
    Page<AdminSanction> findAllByOrderByCreatedAtDescSanctionIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = "targetMember")
    @Query(
            value = "select s from AdminSanction s " +
                    "order by coalesce(s.releasedAt, s.createdAt) desc, s.sanctionId desc",
            countQuery = "select count(s) from AdminSanction s"
    )
    Page<AdminSanction> findAllForAuditOrderByActionAtDesc(Pageable pageable);

    // ALL 통합 감사 풀 조회에서 불필요한 COUNT(*)를 생략한다.
    @EntityGraph(attributePaths = "targetMember")
    @Query("select s from AdminSanction s " +
            "order by coalesce(s.releasedAt, s.createdAt) desc, s.sanctionId desc")
    List<AdminSanction> findRecentForAudit(Pageable pageable);

    @EntityGraph(attributePaths = "targetMember")
    Page<AdminSanction> findBySanctionStatusOrderByCreatedAtDescSanctionIdDesc(AdminSanction.SanctionStatus status, Pageable pageable);

    @Query(
            value = "select s from AdminSanction s join fetch s.targetMember m " +
                    "where s.sanctionStatus = :status " +
                    "and s.startsAt <= :now " +
                    "and (s.endsAt is null or s.endsAt >= :now) " +
                    "and not exists (" +
                    "  select newer.sanctionId from AdminSanction newer " +
                    "  where newer.targetMember = s.targetMember " +
                    "  and newer.sanctionStatus = :status " +
                    "  and newer.startsAt <= :now " +
                    "  and (newer.endsAt is null or newer.endsAt >= :now) " +
                    "  and (newer.createdAt > s.createdAt " +
                    "    or (newer.createdAt = s.createdAt and newer.sanctionId > s.sanctionId))" +
                    ") " +
                    "order by s.createdAt desc, s.sanctionId desc",
            countQuery = "select count(s) from AdminSanction s " +
                    "where s.sanctionStatus = :status " +
                    "and s.startsAt <= :now " +
                    "and (s.endsAt is null or s.endsAt >= :now) " +
                    "and not exists (" +
                    "  select newer.sanctionId from AdminSanction newer " +
                    "  where newer.targetMember = s.targetMember " +
                    "  and newer.sanctionStatus = :status " +
                    "  and newer.startsAt <= :now " +
                    "  and (newer.endsAt is null or newer.endsAt >= :now) " +
                    "  and (newer.createdAt > s.createdAt " +
                    "    or (newer.createdAt = s.createdAt and newer.sanctionId > s.sanctionId))" +
                    ")"
    )
    Page<AdminSanction> findCurrentActiveLatestByMember(@Param("status") AdminSanction.SanctionStatus status,
                                                        @Param("now") LocalDateTime now,
                                                        Pageable pageable);

    @EntityGraph(attributePaths = "targetMember")
    List<AdminSanction> findByTargetMemberOrderByCreatedAtDescSanctionIdDesc(Member targetMember, Pageable pageable);

    @EntityGraph(attributePaths = "targetMember")
    Optional<AdminSanction> findTopByTargetMemberMemberIdAndSanctionStatusOrderByCreatedAtDescSanctionIdDesc(
            long memberId, AdminSanction.SanctionStatus status);
    boolean existsByTargetMemberMemberIdAndSanctionStatusAndStartsAtLessThanEqualAndEndsAtGreaterThanEqual(
            long memberId, AdminSanction.SanctionStatus status, LocalDateTime now1, LocalDateTime now2);
    boolean existsByTargetMemberMemberIdAndSanctionStatusAndStartsAtLessThanEqualAndEndsAtIsNull(
            long memberId, AdminSanction.SanctionStatus status, LocalDateTime now);
}
