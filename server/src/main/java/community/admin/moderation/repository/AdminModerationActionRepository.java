package community.admin.moderation.repository;

import community.admin.moderation.entity.AdminModerationAction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AdminModerationActionRepository extends JpaRepository<AdminModerationAction, Long> {
    Page<AdminModerationAction> findAllByOrderByCreatedAtDescModerationActionIdDesc(Pageable pageable);

    // ALL 통합 감사 풀 조회에서 불필요한 COUNT(*)를 생략한다.
    @Query("select a from AdminModerationAction a order by a.createdAt desc, a.moderationActionId desc")
    List<AdminModerationAction> findRecentForAudit(Pageable pageable);
}
