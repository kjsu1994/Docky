package community.admin.banner.entity;

import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ADMIN_BANNER_TB", indexes = {
        @Index(
                name = "idx_admin_banner_admin_read",
                columnList = "placement, banner_type, active_yn, priority, createdAt, banner_id"
        ),
        @Index(
                name = "idx_admin_banner_public_read",
                columnList = "active_yn, placement, target_audience, priority, createdAt, banner_id"
        )
})
public class AdminBanner extends AuditingFields {

    public enum BannerType {
        NOTICE,
        AD
    }

    public enum Placement {
        HOME_HERO
    }

    public enum RenderMode {
        CONTENT,
        ADSENSE
    }

    public enum TargetAudience {
        ALL,
        GUEST,
        USER,
        ADMIN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "admin_banner_seq")
    @SequenceGenerator(name = "admin_banner_seq", sequenceName = "ADMIN_BANNER_SEQ", allocationSize = 1)
    @Column(name = "banner_id")
    private Long bannerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "banner_type", nullable = false, length = 20)
    private BannerType bannerType = BannerType.NOTICE;

    @Enumerated(EnumType.STRING)
    @Column(name = "placement", nullable = false, length = 40)
    private Placement placement = Placement.HOME_HERO;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "link_url", length = 500)
    private String linkUrl;

    @Column(name = "cta_text", length = 60)
    private String ctaText;

    @Enumerated(EnumType.STRING)
    @Column(name = "render_mode", nullable = false, length = 20)
    private RenderMode renderMode = RenderMode.CONTENT;

    @Column(name = "ad_provider", length = 30)
    private String adProvider;

    @Column(name = "adsense_client", length = 80)
    private String adsenseClient;

    @Column(name = "adsense_slot", length = 40)
    private String adsenseSlot;

    @Column(name = "priority", nullable = false)
    private Integer priority = 0;

    @Column(name = "start_at")
    private LocalDateTime startAt;

    @Column(name = "end_at")
    private LocalDateTime endAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_audience", nullable = false, length = 20)
    private TargetAudience targetAudience = TargetAudience.ALL;

    @Column(name = "active_yn", nullable = false)
    private Boolean activeYn = Boolean.TRUE;
}
