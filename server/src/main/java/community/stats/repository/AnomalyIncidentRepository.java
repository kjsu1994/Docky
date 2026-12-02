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
    Page<AnomalyIncident> findAllByOrderByCreatedAtDescIncidentIdDesc(Pageable pageable);
    Page<AnomalyIncident> findByIncidentStatusOrderByCreatedAtDescIncidentIdDesc(AnomalyIncident.IncidentStatus status, Pageable pageable);
    long countByIncidentStatus(AnomalyIncident.IncidentStatus status);
    List<AnomalyIncident> findByCreatedAtAfterOrderByCreatedAtDescIncidentIdDesc(LocalDateTime from, Pageable pageable);

    @Query("select i.incidentStatus, count(i) " +
            "from AnomalyIncident i " +
            "where i.createdAt > :from " +
            "group by i.incidentStatus")
    List<Object[]> countByStatusSince(@Param("from") LocalDateTime from);

    @Query(value = "SELECT COUNT(DISTINCT actor_id) " +
            "FROM ANOMALY_INCIDENT_TB " +
            "WHERE created_at > :from",
            nativeQuery = true)
    long countDistinctActorsSince(@Param("from") LocalDateTime from);

    @Query(value = "SELECT COUNT(*) " +
            "FROM (" +
            "    SELECT actor_id " +
            "    FROM ANOMALY_INCIDENT_TB " +
            "    WHERE created_at > :from " +
            "    GROUP BY actor_id " +
            "    HAVING COUNT(*) >= 2" +
            ") repeated_actor",
            nativeQuery = true)
    long countRepeatedActorsSince(@Param("from") LocalDateTime from);

    @Query("select i.createdAt, i.resolvedAt " +
            "from AnomalyIncident i " +
            "where i.createdAt > :from " +
            "and i.resolvedAt is not null " +
            "order by i.resolvedAt desc, i.incidentId desc")
    List<Object[]> findResolveWindowsSince(@Param("from") LocalDateTime from, Pageable pageable);
}
