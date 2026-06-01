package community.stats.repository;

import community.stats.entity.AnomalyIncident;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface AnomalyIncidentRepository extends JpaRepository<AnomalyIncident, Long> {
    Page<AnomalyIncident> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<AnomalyIncident> findByIncidentStatusOrderByCreatedAtDesc(AnomalyIncident.IncidentStatus status, Pageable pageable);
    long countByIncidentStatus(AnomalyIncident.IncidentStatus status);
    List<AnomalyIncident> findByCreatedAtAfterOrderByCreatedAtDesc(LocalDateTime from, Pageable pageable);

    @Query("select i.incidentStatus, count(i) " +
            "from AnomalyIncident i " +
            "where i.createdAt > :from " +
            "group by i.incidentStatus")
    List<Object[]> countByStatusSince(@Param("from") LocalDateTime from);

    @Query("select i.actorId, count(i) " +
            "from AnomalyIncident i " +
            "where i.createdAt > :from " +
            "group by i.actorId")
    List<Object[]> countByActorSince(@Param("from") LocalDateTime from);

    @Query("select i.createdAt, i.resolvedAt " +
            "from AnomalyIncident i " +
            "where i.createdAt > :from " +
            "and i.resolvedAt is not null")
    List<Object[]> findResolveWindowsSince(@Param("from") LocalDateTime from);
}
