package community.facility.library.entity;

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
@Table(name = "LIBRARY_LOT_TB")
@SequenceGenerator(
        name = "library_lot_seq_gen",
        sequenceName = "LIBRARY_LOT_SEQ",
        allocationSize = 1
)
public class LibraryLot extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "library_lot_seq_gen")
    @Column(name = "LIBRARY_LOT_ID")
    private Long libraryLotId;

    @Column(name = "LIBRARY_NAME", nullable = false, length = 300)
    private String libraryName;

    @Column(name = "SIDO_NAME", length = 120)
    private String sidoName;

    @Column(name = "SIGUNGU_NAME", length = 120)
    private String sigunguName;

    @Column(name = "LIBRARY_TYPE", length = 120)
    private String libraryType;

    @Column(name = "CLOSED_DAY", length = 500)
    private String closedDay;

    @Column(name = "WEEKDAY_START", length = 60)
    private String weekdayStart;

    @Column(name = "WEEKDAY_END", length = 60)
    private String weekdayEnd;

    @Column(name = "SATURDAY_START", length = 60)
    private String saturdayStart;

    @Column(name = "SATURDAY_END", length = 60)
    private String saturdayEnd;

    @Column(name = "HOLIDAY_START", length = 60)
    private String holidayStart;

    @Column(name = "HOLIDAY_END", length = 60)
    private String holidayEnd;

    @Column(name = "READING_SEAT_COUNT")
    private Integer readingSeatCount;

    @Column(name = "BOOK_COUNT")
    private Integer bookCount;

    @Column(name = "SERIAL_COUNT")
    private Integer serialCount;

    @Column(name = "NON_BOOK_COUNT")
    private Integer nonBookCount;

    @Column(name = "LENDABLE_COUNT")
    private Integer lendableCount;

    @Column(name = "LENDABLE_DAYS")
    private Integer lendableDays;

    @Column(name = "ROAD_ADDRESS", length = 500)
    private String roadAddress;

    @Column(name = "OPERATOR_NAME", length = 200)
    private String operatorName;

    @Column(name = "PHONE_NUMBER", length = 80)
    private String phoneNumber;

    @Column(name = "SITE_AREA")
    private Double siteArea;

    @Column(name = "BUILDING_AREA")
    private Double buildingArea;

    @Column(name = "HOMEPAGE_URL", length = 500)
    private String homepageUrl;

    @Column(name = "LATITUDE")
    private Double latitude;

    @Column(name = "LONGITUDE")
    private Double longitude;

    @Column(name = "DATA_BASE_DATE")
    private LocalDate dataBaseDate;

    @Column(name = "PROVIDER_CODE", length = 80)
    private String providerCode;

    @Column(name = "PROVIDER_NAME", length = 200)
    private String providerName;
}
