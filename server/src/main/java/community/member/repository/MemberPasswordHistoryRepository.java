package community.member.repository;

import community.member.entity.MemberPasswordHistory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MemberPasswordHistoryRepository extends JpaRepository<MemberPasswordHistory, Long> {
    List<MemberPasswordHistory> findByMemberIdOrderByCreatedAtDescPasswordHistoryIdDesc(Long memberId, Pageable pageable);
}
