package community.admin.role.repository;

import community.admin.role.entity.AdminRoleAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminRoleAuditRepository extends JpaRepository<AdminRoleAudit, Long> {
    Page<AdminRoleAudit> findAllByOrderByCreatedAtDescRoleAuditIdDesc(Pageable pageable);
}
