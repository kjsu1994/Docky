package community.notification.entity;

import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Lob;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "MEMBER_NOTIFICATION_TB", indexes = {
        @Index(name = "idx_member_notif_member_created", columnList = "member_id, createdAt, notification_id"),
        @Index(name = "idx_member_notif_member_read_created", columnList = "member_id, read_yn, createdAt, notification_id")
})
public class MemberNotification extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "member_notification_seq")
    @SequenceGenerator(name = "member_notification_seq", sequenceName = "MEMBER_NOTIFICATION_SEQ", allocationSize = 1)
    @Column(name = "notification_id")
    private Long notificationId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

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
