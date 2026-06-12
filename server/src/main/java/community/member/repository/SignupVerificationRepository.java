package community.member.repository;

import community.member.entity.SignupVerification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SignupVerificationRepository extends JpaRepository<SignupVerification, Long> {
    Optional<SignupVerification> findByEmail(String email);
    Optional<SignupVerification> findByEmailAndPurpose(String email, SignupVerification.Purpose purpose);
}
