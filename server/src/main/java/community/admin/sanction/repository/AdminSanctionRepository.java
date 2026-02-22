package community.admin.sanction.repository;

import community.admin.sanction.entity.AdminSanction;
import community.member.entity.Member;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AdminSanctionRepository extends JpaRepository<AdminSanction, Long> {
    Page<AdminSanction> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<AdminSanction> findBySanctionStatusOrderByCreatedAtDesc(AdminSanction.SanctionStatus status, Pageable pageable);
    List<AdminSanction> findBySanctionStatusOrderByCreatedAtDesc(AdminSanction.SanctionStatus status);
    List<AdminSanction> findByTargetMemberOrderByCreatedAtDesc(Member targetMember);
    Optional<AdminSanction> findTopByTargetMemberMemberIdAndSanctionStatusOrderByCreatedAtDesc(
            long memberId, AdminSanction.SanctionStatus status);
    boolean existsByTargetMemberMemberIdAndSanctionStatusAndStartsAtLessThanEqualAndEndsAtGreaterThanEqual(
            long memberId, AdminSanction.SanctionStatus status, LocalDateTime now1, LocalDateTime now2);
    boolean existsByTargetMemberMemberIdAndSanctionStatusAndStartsAtLessThanEqualAndEndsAtIsNull(
            long memberId, AdminSanction.SanctionStatus status, LocalDateTime now);
}
