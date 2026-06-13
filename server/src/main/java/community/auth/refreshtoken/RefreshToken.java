package community.auth.refreshtoken;

import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;
import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(
        name = "refresh_token",
        indexes = {
                @Index(name = "idx_refresh_member_active", columnList = "member_id, revoked_at, expires_at"),
                @Index(name = "idx_refresh_session", columnList = "session_id")
        }
)
public class RefreshToken {
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Id
    @Column(name = "refresh_token_id")
    private Long refreshTokenId;
    @Column(name = "refresh_token", nullable = false)
    private String refreshToken;

    @Column(name = "member_id")
    private Long memberId;

    @Column(name = "session_id", length = 64)
    private String sessionId;

    @Column(name = "remember_yn", nullable = false)
    private boolean remember;

    @Column(name = "device_label", length = 180)
    private String deviceLabel;

    @Column(name = "client_ip_hash", length = 64)
    private String clientIpHash;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "last_used_at")
    private LocalDateTime lastUsedAt;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    public boolean isActive(LocalDateTime now) {
        return revokedAt == null && (expiresAt == null || expiresAt.isAfter(now));
    }

    public void revoke(LocalDateTime now) {
        this.revokedAt = now;
    }
}
