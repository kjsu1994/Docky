package community.member.entity;

import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "signup_verification")
@SequenceGenerator(
        name = "signup_verification_seq_gen",
        sequenceName = "signup_verification_seq",
        allocationSize = 1
)
public class SignupVerification extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "signup_verification_seq_gen")
    private Long signupVerificationId;

    @Column(nullable = false, unique = true, length = 255)
    private String email;

    @Column(name = "verification_code_hash", nullable = false, length = 255)
    private String verificationCodeHash;

    @Column(nullable = false)
    private boolean verified;

    @Column(nullable = false)
    private LocalDateTime expiresAt;

    @Column
    private LocalDateTime verifiedAt;

    public void issueNewCode(String verificationCodeHash, LocalDateTime expiresAt) {
        // 이메일 재발송 시 기존 인증 상태를 초기화하고 새 만료시각으로 교체한다.
        // Reset previous verification state before issuing a fresh code for signup.
        this.verificationCodeHash = verificationCodeHash;
        this.expiresAt = expiresAt;
        this.verified = false;
        this.verifiedAt = null;
    }

    public void markVerified(LocalDateTime verifiedAt) {
        this.verified = true;
        this.verifiedAt = verifiedAt;
    }
}
