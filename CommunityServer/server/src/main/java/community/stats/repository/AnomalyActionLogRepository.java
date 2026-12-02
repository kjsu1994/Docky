package community.stats.repository;

import community.stats.entity.AnomalyActionLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AnomalyActionLogRepository extends JpaRepository<AnomalyActionLog, Long> {
    List<AnomalyActionLog> findByIncidentIncidentIdOrderByCreatedAtDescActionLogIdDesc(Long incidentId, Pageable pageable);
    Page<AnomalyActionLog> findAllByOrderByCreatedAtDescActionLogIdDesc(Pageable pageable);

    // ALL 통합 감사 풀 조회에서 불필요한 COUNT(*)를 생략한다.
    @Query("select l from AnomalyActionLog l order by l.createdAt desc, l.actionLogId desc")
    List<AnomalyActionLog> findRecentForAudit(Pageable pageable);
}
