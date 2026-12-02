package community.member.repository;

import community.member.entity.LevelExperienceLedger;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface LevelExperienceLedgerRepository extends JpaRepository<LevelExperienceLedger, Long> {
    boolean existsByMemberMemberIdAndEventKey(long memberId, String eventKey);
    long countByMemberMemberId(long memberId);

    Optional<LevelExperienceLedger> findFirstByMemberMemberIdAndEventTypeOrderByCreatedAtDescLedgerIdDesc(
            long memberId,
            LevelExperienceLedger.ExperienceEventType eventType
    );

    Page<LevelExperienceLedger> findByMemberMemberIdOrderByCreatedAtDescLedgerIdDesc(long memberId, Pageable pageable);

    @Query("SELECT COALESCE(SUM(l.grantedExp), 0) FROM LevelExperienceLedger l WHERE l.member.memberId = :memberId")
    int sumGrantedExpByMemberId(@Param("memberId") long memberId);
}
