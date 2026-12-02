package community.member.privacy.repository;

import community.member.privacy.entity.MemberConsent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MemberConsentRepository extends JpaRepository<MemberConsent, Long> {
    List<MemberConsent> findByMemberIdOrderByConsentTypeAsc(Long memberId);

    Optional<MemberConsent> findByMemberIdAndConsentType(Long memberId, MemberConsent.ConsentType consentType);
}
