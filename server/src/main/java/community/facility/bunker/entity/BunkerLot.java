package community.facility.bunker.entity;

import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "BUNKER_LOT_TB")
@SequenceGenerator(
        name = "bunker_lot_seq_gen",
        sequenceName = "BUNKER_LOT_SEQ",
        allocationSize = 1
)
public class BunkerLot extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "bunker_lot_seq_gen")
    @Column(name = "BUNKER_LOT_ID")
    private Long bunkerLotId;

    @Column(name = "LOCAL_GOV_CODE", length = 40)
    private String localGovCode;

    @Column(name = "MANAGEMENT_NO", nullable = false, length = 120)
    private String managementNo;

    @Column(name = "FULL_ADDRESS", length = 500)
    private String fullAddress;

    @Column(name = "ROAD_ADDRESS", length = 500)
    private String roadAddress;

    @Column(name = "ROAD_ZIP_CODE", length = 20)
    private String roadZipCode;

    @Column(name = "DATA_UPDATE_TYPE", length = 20)
    private String dataUpdateType;

    @Column(name = "DESIGNATION_DATE")
    private LocalDate designationDate;

    @Column(name = "RELEASE_DATE")
    private LocalDate releaseDate;

    @Column(name = "OPERATION_STATUS", length = 80)
    private String operationStatus;

    @Column(name = "FACILITY_NAME", nullable = false, length = 300)
    private String facilityName;

    @Column(name = "FACILITY_CATEGORY", length = 120)
    private String facilityCategory;

    @Column(name = "FACILITY_LOCATION", length = 40)
    private String facilityLocation;

    @Column(name = "FACILITY_AREA_SQM")
    private Double facilityAreaSquareMeter;

    @Column(name = "MAX_CAPACITY")
    private Integer maxCapacity;

    @Column(name = "LAST_MODIFIED_AT", length = 40)
    private String lastModifiedAt;

    @Column(name = "LATITUDE")
    private Double latitude;

    @Column(name = "LONGITUDE")
    private Double longitude;

    @Column(name = "COORDINATE_X")
    private Double coordinateX;

    @Column(name = "COORDINATE_Y")
    private Double coordinateY;

    @Column(name = "DATA_UPDATED_AT", length = 40)
    private String dataUpdatedAt;
}
