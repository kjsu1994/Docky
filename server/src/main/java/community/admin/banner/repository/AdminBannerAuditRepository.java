package community.admin.banner.repository;

import community.admin.banner.entity.AdminBannerAudit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AdminBannerAuditRepository extends JpaRepository<AdminBannerAudit, Long> {
    Page<AdminBannerAudit> findAllByOrderByCreatedAtDescBannerAuditIdDesc(Pageable pageable);

    // ALL 통합 감사 풀 조회에서 불필요한 COUNT(*)를 생략한다.
    @Query("select a from AdminBannerAudit a order by a.createdAt desc, a.bannerAuditId desc")
    List<AdminBannerAudit> findRecentForAudit(Pageable pageable);
}
