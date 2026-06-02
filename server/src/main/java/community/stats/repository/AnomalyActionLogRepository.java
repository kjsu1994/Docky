package community.stats.repository;

import community.stats.entity.AnomalyActionLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AnomalyActionLogRepository extends JpaRepository<AnomalyActionLog, Long> {
    List<AnomalyActionLog> findByIncidentIncidentIdOrderByCreatedAtDescActionLogIdDesc(Long incidentId, Pageable pageable);
    Page<AnomalyActionLog> findAllByOrderByCreatedAtDescActionLogIdDesc(Pageable pageable);
}
