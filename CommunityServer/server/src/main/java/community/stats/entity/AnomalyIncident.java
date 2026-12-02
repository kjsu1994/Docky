package community.stats.entity;

import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ANOMALY_INCIDENT_TB", indexes = {
        @Index(name = "idx_anomaly_incident_created_id", columnList = "createdAt, incident_id"),
        @Index(name = "idx_anomaly_incident_status_created_id", columnList = "incident_status, createdAt, incident_id"),
        @Index(name = "idx_anomaly_incident_resolved_id", columnList = "resolved_at, incident_id"),
        @Index(name = "idx_anomaly_incident_created_actor", columnList = "createdAt, actor_id")
})
public class AnomalyIncident extends AuditingFields {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "anomaly_incident_seq")
    @SequenceGenerator(name = "anomaly_incident_seq", sequenceName = "ANOMALY_INCIDENT_SEQ", allocationSize = 1)
    @Column(name = "incident_id")
    private Long incidentId;

    @Column(name = "metric", nullable = false, length = 100)
    private String metric;

    @Column(name = "actor_id", nullable = false, length = 120)
    private String actorId;

    @Column(name = "event_count", nullable = false)
    private long eventCount;

    @Column(name = "z_score", nullable = false)
    private double zScore;

    @Column(name = "hard_limit_per_minute", nullable = false)
    private long hardLimitPerMinute;

    @Column(name = "limit_exceeded", nullable = false)
    private boolean limitExceeded;

    @Column(name = "z_score_exceeded", nullable = false)
    private boolean zScoreExceeded;

    @Enumerated(EnumType.STRING)
    @Column(name = "incident_status", nullable = false, length = 30)
    private IncidentStatus incidentStatus = IncidentStatus.NEW;

    @Column(name = "assignee", length = 100)
    private String assignee;

    @Lob
    @Column(name = "note")
    private String note;

    @Column(name = "action_taken", length = 80)
    private String actionTaken;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    public enum IncidentStatus {
        NEW,
        REVIEWING,
        RESOLVED,
        FALSE_POSITIVE
    }
}
