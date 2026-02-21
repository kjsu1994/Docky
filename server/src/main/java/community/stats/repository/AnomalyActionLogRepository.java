package community.stats.repository;

import community.stats.entity.AnomalyActionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AnomalyActionLogRepository extends JpaRepository<AnomalyActionLog, Long> {
    List<AnomalyActionLog> findByIncidentIncidentIdOrderByCreatedAtDesc(Long incidentId);
}
