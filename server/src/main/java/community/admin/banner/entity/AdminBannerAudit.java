package community.admin.banner.entity;

import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ADMIN_BANNER_AUDIT_TB", indexes = {
        @Index(name = "idx_admin_banner_audit_created_id", columnList = "createdAt, banner_audit_id"),
        @Index(name = "idx_admin_banner_audit_banner_created", columnList = "banner_id, createdAt, banner_audit_id")
})
public class AdminBannerAudit extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "admin_banner_audit_seq")
    @SequenceGenerator(name = "admin_banner_audit_seq", sequenceName = "ADMIN_BANNER_AUDIT_SEQ", allocationSize = 1)
    @Column(name = "banner_audit_id")
    private Long bannerAuditId;

    @Column(name = "banner_id")
    private Long bannerId;

    @Column(name = "action_type", nullable = false, length = 40)
    private String actionType;

    @Column(name = "actor_member_id")
    private Long actorMemberId;

    @Column(name = "actor_email", nullable = false, length = 100)
    private String actorEmail;

    @Column(name = "banner_title", length = 200)
    private String bannerTitle;

    @Column(name = "placement", length = 40)
    private String placement;

    @Column(name = "active_yn")
    private Boolean activeYn;

    @Column(name = "detail", length = 1000)
    private String detail;
}
