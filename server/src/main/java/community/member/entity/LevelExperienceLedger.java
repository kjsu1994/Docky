package community.member.entity;

import community.config.AuditingFields;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.NotFound;
import org.hibernate.annotations.NotFoundAction;

import javax.persistence.*;

@Getter
@Setter
@Entity
@Table(
        name = "LEVEL_XP_LEDGER_TB",
        indexes = {
                @Index(name = "idx_level_xp_member_created_id", columnList = "member_id, createdAt, ledger_id"),
                @Index(name = "idx_level_xp_member_event_created_id", columnList = "member_id, event_type, createdAt, ledger_id"),
                @Index(name = "idx_level_xp_member_event_key", columnList = "member_id, event_key")
        }
)
public class LevelExperienceLedger extends AuditingFields {

    public enum ExperienceEventType {
        BOARD_CREATE,
        COMMENT_CREATE,
        BOARD_LIKE_RECEIVED,
        COMMENT_LIKE_RECEIVED,
        GAME_WIN,
        GAME_LOSS,
        GAME_DRAW,
        GAME_COMPLETE,
        MANUAL_ADJUST
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "ledger_id")
    private Long ledgerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 40)
    private ExperienceEventType eventType;

    @Column(name = "event_key", length = 120)
    private String eventKey;

    @Column(name = "base_exp", nullable = false)
    private int baseExp;

    @Column(name = "penalty_exp", nullable = false)
    private int penaltyExp;

    @Column(name = "granted_exp", nullable = false)
    private int grantedExp;

    @Column(name = "reference_type", length = 40)
    private String referenceType;

    @Column(name = "reference_id", length = 80)
    private String referenceId;

    @Column(name = "reason", length = 255)
    private String reason;

    @Column(name = "source_ip", length = 64)
    private String sourceIp;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    @NotFound(action = NotFoundAction.IGNORE)
    private Member member;
}
