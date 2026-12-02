package community.admin.sanction.entity;

import community.config.AuditingFields;
import community.member.entity.Member;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ADMIN_SANCTION_TB", indexes = {
        @Index(name = "idx_admin_sanction_created_id", columnList = "createdAt, sanction_id"),
        @Index(name = "idx_admin_sanction_released_id", columnList = "released_at, sanction_id"),
        @Index(name = "idx_admin_sanction_status_created_id", columnList = "sanction_status, createdAt, sanction_id"),
        @Index(name = "idx_admin_sanction_target_created_id", columnList = "target_member_id, createdAt, sanction_id"),
        @Index(name = "idx_admin_sanction_active_member", columnList = "target_member_id, sanction_status, starts_at, ends_at")
})
public class AdminSanction extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "admin_sanction_seq")
    @SequenceGenerator(name = "admin_sanction_seq", sequenceName = "ADMIN_SANCTION_SEQ", allocationSize = 1)
    @Column(name = "sanction_id")
    private Long sanctionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_member_id", nullable = false)
    private Member targetMember;

    @Enumerated(EnumType.STRING)
    @Column(name = "sanction_type", nullable = false, length = 40)
    private SanctionType sanctionType = SanctionType.ACCOUNT_SUSPEND;

    @Enumerated(EnumType.STRING)
    @Column(name = "sanction_status", nullable = false, length = 30)
    private SanctionStatus sanctionStatus = SanctionStatus.ACTIVE;

    @Column(name = "reason", nullable = false, length = 500)
    private String reason;

    @Column(name = "starts_at", nullable = false)
    private LocalDateTime startsAt;

    @Column(name = "ends_at")
    private LocalDateTime endsAt;

    @Column(name = "release_reason", length = 500)
    private String releaseReason;

    @Column(name = "released_by_member_id")
    private Long releasedByMemberId;

    @Column(name = "released_by_email", length = 100)
    private String releasedByEmail;

    @Column(name = "released_at")
    private LocalDateTime releasedAt;

    public enum SanctionType {
        ACCOUNT_SUSPEND
    }

    public enum SanctionStatus {
        ACTIVE,
        RELEASED
    }
}
