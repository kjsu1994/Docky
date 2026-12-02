package community.stats.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "ANOMALY_ACTION_LOG_TB", indexes = {
        @Index(name = "idx_anomaly_action_log_created_id", columnList = "created_at, action_log_id"),
        @Index(name = "idx_anomaly_action_log_incident_created_id", columnList = "incident_id, created_at, action_log_id")
})
public class AnomalyActionLog {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "anomaly_action_log_seq")
    @SequenceGenerator(name = "anomaly_action_log_seq", sequenceName = "ANOMALY_ACTION_LOG_SEQ", allocationSize = 1)
    @Column(name = "action_log_id")
    private Long actionLogId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "incident_id", nullable = false)
    private AnomalyIncident incident;

    @Column(name = "action_type", nullable = false, length = 80)
    private String actionType;

    @Column(name = "actor", nullable = false, length = 100)
    private String actor;

    @Lob
    @Column(name = "description", nullable = false)
    private String description;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
