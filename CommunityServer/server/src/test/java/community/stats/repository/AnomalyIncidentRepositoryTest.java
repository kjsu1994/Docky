package community.stats.repository;

import community.stats.entity.AnomalyIncident;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class AnomalyIncidentRepositoryTest {

    @Autowired
    private AnomalyIncidentRepository anomalyIncidentRepository;

    @Test
    void aggregateQueriesReturnStatusActorAndBoundedResolveWindows() {
        LocalDateTime from = LocalDateTime.now().minusDays(1);
        LocalDateTime now = LocalDateTime.now().withNano(0);
        LocalDateTime olderResolvedAt = now.minusMinutes(20);
        LocalDateTime latestResolvedAt = now.minusMinutes(5);
        anomalyIncidentRepository.save(incident("login.attempt", "member-1", AnomalyIncident.IncidentStatus.NEW, null));
        anomalyIncidentRepository.save(incident("login.attempt", "member-1", AnomalyIncident.IncidentStatus.REVIEWING, null));
        anomalyIncidentRepository.save(incident("queue.wait", "member-2", AnomalyIncident.IncidentStatus.RESOLVED, olderResolvedAt));
        anomalyIncidentRepository.save(incident("queue.wait", "member-3", AnomalyIncident.IncidentStatus.RESOLVED, latestResolvedAt));
        anomalyIncidentRepository.flush();

        Map<AnomalyIncident.IncidentStatus, Long> statusCounts = anomalyIncidentRepository.countByStatusSince(from).stream()
                .collect(Collectors.toMap(
                        row -> (AnomalyIncident.IncidentStatus) row[0],
                        row -> ((Number) row[1]).longValue()
                ));
        long actorCount = anomalyIncidentRepository.countDistinctActorsSince(from);
        long repeatedActorCount = anomalyIncidentRepository.countRepeatedActorsSince(from);
        List<Object[]> resolveWindows = anomalyIncidentRepository.findResolveWindowsSince(from, PageRequest.of(0, 1));

        assertThat(statusCounts).containsEntry(AnomalyIncident.IncidentStatus.NEW, 1L);
        assertThat(statusCounts).containsEntry(AnomalyIncident.IncidentStatus.REVIEWING, 1L);
        assertThat(statusCounts).containsEntry(AnomalyIncident.IncidentStatus.RESOLVED, 2L);
        assertThat(actorCount).isEqualTo(3L);
        assertThat(repeatedActorCount).isEqualTo(1L);
        assertThat(resolveWindows).hasSize(1);
        assertThat(resolveWindows.get(0)[1]).isEqualTo(latestResolvedAt);
    }

    @Test
    void exportQueryHonorsPageableLimit() {
        LocalDateTime from = LocalDateTime.now().minusDays(1);
        anomalyIncidentRepository.save(incident("login.attempt", "member-1", AnomalyIncident.IncidentStatus.NEW, null));
        anomalyIncidentRepository.save(incident("queue.wait", "member-2", AnomalyIncident.IncidentStatus.REVIEWING, null));
        anomalyIncidentRepository.save(incident("boards.write", "member-3", AnomalyIncident.IncidentStatus.RESOLVED, LocalDateTime.now()));
        anomalyIncidentRepository.flush();

        List<AnomalyIncident> rows = anomalyIncidentRepository.findByCreatedAtAfterOrderByCreatedAtDescIncidentIdDesc(
                from,
                PageRequest.of(0, 2)
        );

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).getCreatedAt()).isAfterOrEqualTo(rows.get(1).getCreatedAt());
    }

    private AnomalyIncident incident(String metric,
                                     String actorId,
                                     AnomalyIncident.IncidentStatus status,
                                     LocalDateTime resolvedAt) {
        AnomalyIncident incident = new AnomalyIncident();
        incident.setMetric(metric);
        incident.setActorId(actorId);
        incident.setEventCount(10);
        incident.setZScore(2.0);
        incident.setHardLimitPerMinute(100);
        incident.setLimitExceeded(false);
        incident.setZScoreExceeded(true);
        incident.setIncidentStatus(status);
        incident.setResolvedAt(resolvedAt);
        return incident;
    }
}
