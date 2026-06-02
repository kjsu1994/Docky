package community.admin.moderation.repository;

import community.admin.moderation.entity.AdminModerationAction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminModerationActionRepository extends JpaRepository<AdminModerationAction, Long> {
    Page<AdminModerationAction> findAllByOrderByCreatedAtDescModerationActionIdDesc(Pageable pageable);
}
