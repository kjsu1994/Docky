package community.member.privacy.entity;

import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.SequenceGenerator;
import javax.persistence.Table;
import javax.persistence.UniqueConstraint;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "MEMBER_CONSENT_TB",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_member_consent_member_type", columnNames = {"member_id", "consent_type"})
        }
)
public class MemberConsent extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "member_consent_seq")
    @SequenceGenerator(name = "member_consent_seq", sequenceName = "MEMBER_CONSENT_SEQ", allocationSize = 1)
    @Column(name = "consent_id")
    private Long consentId;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "consent_type", nullable = false, length = 60)
    private ConsentType consentType;

    @Column(name = "granted_yn", nullable = false)
    private boolean grantedYn;

    @Column(name = "source", length = 60)
    private String source;

    public enum ConsentType {
        TERMS_OF_SERVICE(true, "서비스 이용약관"),
        PRIVACY_POLICY(true, "개인정보 처리방침"),
        ADS_PERSONALIZATION(false, "맞춤 광고");

        private final boolean required;
        private final String label;

        ConsentType(boolean required, String label) {
            this.required = required;
            this.label = label;
        }

        public boolean isRequired() {
            return required;
        }

        public String getLabel() {
            return label;
        }
    }
}
