package community.admin.banner.repository;

import community.admin.banner.entity.AdminBannerAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminBannerAuditRepository extends JpaRepository<AdminBannerAudit, Long> {
    Page<AdminBannerAudit> findAllByOrderByCreatedAtDescBannerAuditIdDesc(Pageable pageable);
}
