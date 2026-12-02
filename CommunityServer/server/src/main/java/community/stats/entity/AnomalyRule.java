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
@Table(name = "ANOMALY_RULE_TB")
public class AnomalyRule {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "anomaly_rule_seq")
    @SequenceGenerator(name = "anomaly_rule_seq", sequenceName = "ANOMALY_RULE_SEQ", allocationSize = 1)
    @Column(name = "rule_id")
    private Long ruleId;

    @Column(name = "metric", nullable = false, unique = true, length = 100)
    private String metric;

    @Column(name = "hard_limit_per_minute", nullable = false)
    private long hardLimitPerMinute;

    @Column(name = "zscore_threshold", nullable = false)
    private double zScoreThreshold;

    @Column(name = "enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
