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
@Table(name = "ADMIN_BANNER_EVENT_TB")
public class AdminBannerEvent extends AuditingFields {

    public enum EventType {
        IMPRESSION,
        CLICK
    }

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "admin_banner_event_seq")
    @SequenceGenerator(name = "admin_banner_event_seq", sequenceName = "ADMIN_BANNER_EVENT_SEQ", allocationSize = 1)
    @Column(name = "banner_event_id")
    private Long bannerEventId;

    @Column(name = "banner_id", nullable = false)
    private Long bannerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 20)
    private EventType eventType;

    @Column(name = "placement", length = 40)
    private String placement;

    @Column(name = "member_id")
    private Long memberId;

    @Column(name = "member_email", length = 100)
    private String memberEmail;

    @Column(name = "client_ip", length = 80)
    private String clientIp;

    @Column(name = "user_agent", length = 500)
    private String userAgent;
}
