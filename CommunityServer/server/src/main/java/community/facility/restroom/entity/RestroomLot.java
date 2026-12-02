package community.facility.restroom.entity;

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
@Table(name = "RESTROOM_LOT_TB")
@SequenceGenerator(
        name = "restroom_lot_seq_gen",
        sequenceName = "RESTROOM_LOT_SEQ",
        allocationSize = 1
)
public class RestroomLot extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "restroom_lot_seq_gen")
    @Column(name = "RESTROOM_LOT_ID")
    private Long restroomLotId;

    @Column(name = "MANAGEMENT_NO", nullable = false, unique = true, length = 80)
    private String managementNo;

    @Column(name = "RESTROOM_TYPE", length = 80)
    private String restroomType;

    @Column(name = "RESTROOM_NAME", nullable = false, length = 300)
    private String restroomName;

    @Column(name = "ROAD_ADDRESS", length = 500)
    private String roadAddress;

    @Column(name = "LOT_ADDRESS", length = 500)
    private String lotAddress;

    @Column(name = "MALE_TOILET_COUNT")
    private Integer maleToiletCount;

    @Column(name = "MALE_URINAL_COUNT")
    private Integer maleUrinalCount;

    @Column(name = "MALE_DISABLED_TOILET_COUNT")
    private Integer maleDisabledToiletCount;

    @Column(name = "FEMALE_TOILET_COUNT")
    private Integer femaleToiletCount;

    @Column(name = "FEMALE_DISABLED_TOILET_COUNT")
    private Integer femaleDisabledToiletCount;

    @Column(name = "MANAGER_NAME", length = 200)
    private String managerName;

    @Column(name = "PHONE_NUMBER", length = 80)
    private String phoneNumber;

    @Column(name = "OPENING_TIME", length = 120)
    private String openingTime;

    @Column(name = "OPENING_TIME_DETAIL", length = 500)
    private String openingTimeDetail;

    @Column(name = "OWNERSHIP_TYPE", length = 120)
    private String ownershipType;

    @Column(name = "EMERGENCY_BELL_YN", length = 1)
    private String emergencyBellYn;

    @Column(name = "ENTRANCE_CCTV_YN", length = 1)
    private String entranceCctvYn;

    @Column(name = "DIAPER_CHANGE_YN", length = 1)
    private String diaperChangeYn;

    @Column(name = "LATITUDE")
    private Double latitude;

    @Column(name = "LONGITUDE")
    private Double longitude;

    @Column(name = "DATA_BASE_DATE")
    private LocalDate dataBaseDate;
}
