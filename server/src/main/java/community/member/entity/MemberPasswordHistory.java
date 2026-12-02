package community.member.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Index;
import javax.persistence.Table;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "member_password_history",
        indexes = @Index(
                name = "idx_password_history_member_created",
                columnList = "member_id, created_at, password_history_id"
        )
)
public class MemberPasswordHistory {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "password_history_id")
    private Long passwordHistoryId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public MemberPasswordHistory(Long memberId, String passwordHash) {
        this.memberId = memberId;
        this.passwordHash = passwordHash;
        this.createdAt = LocalDateTime.now();
    }
}
