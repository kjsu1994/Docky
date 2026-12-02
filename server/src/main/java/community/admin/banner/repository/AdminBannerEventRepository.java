package community.admin.banner.repository;

import community.admin.banner.entity.AdminBannerEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminBannerEventRepository extends JpaRepository<AdminBannerEvent, Long> {
}
