package community.facility.parking.entity;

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
@Table(name = "PARKING_LOT_TB")
@SequenceGenerator(
        name = "parking_lot_seq_gen",
        sequenceName = "PARKING_LOT_SEQ",
        allocationSize = 1
)
public class ParkingLot extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "parking_lot_seq_gen")
    @Column(name = "PARKING_LOT_ID")
    private Long parkingLotId;

    @Column(name = "MANAGEMENT_NO", nullable = false, unique = true, length = 80)
    private String managementNo;

    @Column(name = "PARKING_NAME", nullable = false, length = 200)
    private String parkingName;

    @Column(name = "PARKING_CATEGORY", length = 40)
    private String parkingCategory;

    @Column(name = "PARKING_TYPE", length = 40)
    private String parkingType;

    @Column(name = "ROAD_ADDRESS", length = 500)
    private String roadAddress;

    @Column(name = "LOT_ADDRESS", length = 500)
    private String lotAddress;

    @Column(name = "PARKING_SPACES")
    private Integer parkingSpaces;

    @Column(name = "OPERATION_DAYS", length = 120)
    private String operationDays;

    @Column(name = "WEEKDAY_START", length = 20)
    private String weekdayStart;

    @Column(name = "WEEKDAY_END", length = 20)
    private String weekdayEnd;

    @Column(name = "SATURDAY_START", length = 20)
    private String saturdayStart;

    @Column(name = "SATURDAY_END", length = 20)
    private String saturdayEnd;

    @Column(name = "HOLIDAY_START", length = 20)
    private String holidayStart;

    @Column(name = "HOLIDAY_END", length = 20)
    private String holidayEnd;

    @Column(name = "FEE_INFO", length = 40)
    private String feeInfo;

    @Column(name = "BASE_TIME_MINUTES")
    private Integer baseTimeMinutes;

    @Column(name = "BASE_FEE")
    private Integer baseFee;

    @Column(name = "EXTRA_TIME_MINUTES")
    private Integer extraTimeMinutes;

    @Column(name = "EXTRA_FEE")
    private Integer extraFee;

    @Column(name = "DAY_TICKET_TIME_MINUTES")
    private Integer dayTicketTimeMinutes;

    @Column(name = "DAY_TICKET_FEE")
    private Integer dayTicketFee;

    @Column(name = "MONTHLY_FEE")
    private Integer monthlyFee;

    @Column(name = "PAYMENT_METHOD", length = 200)
    private String paymentMethod;

    @Column(name = "PHONE_NUMBER", length = 80)
    private String phoneNumber;

    @Column(name = "LATITUDE")
    private Double latitude;

    @Column(name = "LONGITUDE")
    private Double longitude;

    @Column(name = "ACCESSIBLE_YN", length = 1)
    private String accessibleYn;

    @Column(name = "DATA_BASE_DATE")
    private LocalDate dataBaseDate;

    @Column(name = "PROVIDER_CODE", length = 40)
    private String providerCode;

    @Column(name = "PROVIDER_NAME", length = 200)
    private String providerName;
}
