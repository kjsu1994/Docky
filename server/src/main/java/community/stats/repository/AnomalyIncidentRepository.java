package community.stats.repository;

import community.stats.entity.AnomalyIncident;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface AnomalyIncidentRepository extends JpaRepository<AnomalyIncident, Long> {
    Page<AnomalyIncident> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<AnomalyIncident> findByIncidentStatusOrderByCreatedAtDesc(AnomalyIncident.IncidentStatus status, Pageable pageable);
    long countByIncidentStatus(AnomalyIncident.IncidentStatus status);
    List<AnomalyIncident> findByCreatedAtAfterOrderByCreatedAtDesc(LocalDateTime from);
}
