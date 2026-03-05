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
@Table(name = "MEDICAL_GEOCODE_CACHE_TB")
@SequenceGenerator(
        name = "medical_geocode_cache_seq_gen",
        sequenceName = "MEDICAL_GEOCODE_CACHE_SEQ",
        allocationSize = 1
)
public class MedicalGeocodeCache extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "medical_geocode_cache_seq_gen")
    @Column(name = "MEDICAL_GEOCODE_CACHE_ID")
    private Long medicalGeocodeCacheId;

    @Column(name = "ADDRESS_HASH", nullable = false, unique = true, length = 64)
    private String addressHash;

    @Column(name = "NORMALIZED_ADDRESS", nullable = false, length = 500)
    private String normalizedAddress;

    @Column(name = "STATUS", nullable = false, length = 30)
    private String status;

    @Column(name = "LATITUDE")
    private Double latitude;

    @Column(name = "LONGITUDE")
    private Double longitude;

    @Column(name = "ATTEMPT_COUNT")
    private Integer attemptCount;

    @Column(name = "LAST_ERROR", length = 500)
    private String lastError;

    @Column(name = "LAST_TRIED_AT")
    private LocalDateTime lastTriedAt;
}
