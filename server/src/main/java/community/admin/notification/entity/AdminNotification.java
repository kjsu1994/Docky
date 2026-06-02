package community.admin.notification.entity;

import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ADMIN_NOTIFICATION_TB", indexes = {
        @Index(
                name = "idx_admin_notif_created_id",
                columnList = "createdAt, notification_id"
        ),
        @Index(
                name = "idx_admin_notif_read_created_id",
                columnList = "read_yn, createdAt, notification_id"
        ),
        @Index(
                name = "idx_admin_notif_type_read_created_id",
                columnList = "notification_type, read_yn, createdAt, notification_id"
        )
})
public class AdminNotification extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "admin_notification_seq")
    @SequenceGenerator(name = "admin_notification_seq", sequenceName = "ADMIN_NOTIFICATION_SEQ", allocationSize = 1)
    @Column(name = "notification_id")
    private Long notificationId;

    @Column(name = "notification_type", nullable = false, length = 60)
    private String notificationType;

    @Column(name = "severity", nullable = false, length = 20)
    private String severity;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Lob
    @Column(name = "message")
    private String message;

    @Column(name = "link_url", length = 300)
    private String linkUrl;

    @Lob
    @Column(name = "payload_json")
    private String payloadJson;

    @Column(name = "read_yn", nullable = false)
    private boolean readYn = false;
}
