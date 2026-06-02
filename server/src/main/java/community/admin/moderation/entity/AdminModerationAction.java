package community.admin.moderation.entity;

import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ADMIN_MODERATION_ACTION_TB", indexes = {
        @Index(name = "idx_admin_mod_action_created_id", columnList = "createdAt, moderation_action_id")
})
public class AdminModerationAction extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "admin_moderation_action_seq")
    @SequenceGenerator(name = "admin_moderation_action_seq", sequenceName = "ADMIN_MODERATION_ACTION_SEQ", allocationSize = 1)
    @Column(name = "moderation_action_id")
    private Long moderationActionId;

    @Column(name = "target_type", nullable = false, length = 20)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "action_type", nullable = false, length = 40)
    private String actionType;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "actor_member_id", nullable = false)
    private Long actorMemberId;

    @Column(name = "actor_email", nullable = false, length = 100)
    private String actorEmail;
}
