package community.admin.role.repository;

import community.admin.role.entity.AdminRoleAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AdminRoleAuditRepository extends JpaRepository<AdminRoleAudit, Long> {
    Page<AdminRoleAudit> findAllByOrderByCreatedAtDescRoleAuditIdDesc(Pageable pageable);

    // ALL 통합 감사 풀 조회에서 불필요한 COUNT(*)를 생략한다.
    @Query("select a from AdminRoleAudit a order by a.createdAt desc, a.roleAuditId desc")
    List<AdminRoleAudit> findRecentForAudit(Pageable pageable);
}
