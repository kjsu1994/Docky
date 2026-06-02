package community.admin.banner.repository;

import community.admin.banner.entity.AdminBanner;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface AdminBannerRepository extends JpaRepository<AdminBanner, Long> {

    @Query("SELECT b FROM AdminBanner b " +
            "WHERE (:placement IS NULL OR b.placement = :placement) " +
            "AND (:type IS NULL OR b.bannerType = :type) " +
            "AND (:activeYn IS NULL OR b.activeYn = :activeYn) " +
            "ORDER BY b.priority DESC, b.createdAt DESC, b.bannerId DESC")
    Page<AdminBanner> searchAdminPage(@Param("placement") AdminBanner.Placement placement,
                                      @Param("type") AdminBanner.BannerType type,
                                      @Param("activeYn") Boolean activeYn,
                                      Pageable pageable);

    @Query("SELECT b FROM AdminBanner b " +
            "WHERE b.activeYn = true " +
            "AND (:placement IS NULL OR b.placement = :placement) " +
            "AND (b.startAt IS NULL OR b.startAt <= :now) " +
            "AND (b.endAt IS NULL OR b.endAt >= :now) " +
            "AND b.targetAudience IN :targets " +
            "ORDER BY b.priority DESC, b.createdAt DESC, b.bannerId DESC")
    List<AdminBanner> findPublicDisplay(@Param("placement") AdminBanner.Placement placement,
                                        @Param("targets") Collection<AdminBanner.TargetAudience> targets,
                                        @Param("now") LocalDateTime now,
                                        Pageable pageable);
}
