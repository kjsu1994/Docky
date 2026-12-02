package community.facility.medical.entity;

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
@Table(name = "MEDICAL_GEOCODE_QUEUE_TB")
@SequenceGenerator(
        name = "medical_geocode_queue_seq_gen",
        sequenceName = "MEDICAL_GEOCODE_QUEUE_SEQ",
        allocationSize = 1
)
public class MedicalGeocodeQueue extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "medical_geocode_queue_seq_gen")
    @Column(name = "MEDICAL_GEOCODE_QUEUE_ID")
    private Long medicalGeocodeQueueId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "MEDICAL_LOT_ID", nullable = false)
    private MedicalLot medicalLot;

    @Column(name = "SEED_ADDRESS", length = 500)
    private String seedAddress;

    @Column(name = "STATUS", nullable = false, length = 30)
    private String status;

    @Column(name = "ATTEMPT_COUNT")
    private Integer attemptCount;

    @Column(name = "LAST_ERROR", length = 500)
    private String lastError;

    @Column(name = "LAST_TRIED_AT")
    private LocalDateTime lastTriedAt;

    @Column(name = "LEASED_BY", length = 120)
    private String leasedBy;

    @Column(name = "LEASED_UNTIL")
    private LocalDateTime leasedUntil;
}
