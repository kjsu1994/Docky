package community.facility.medical.entity;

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
@Table(name = "MEDICAL_LOT_TB")
@SequenceGenerator(
        name = "medical_lot_seq_gen",
        sequenceName = "MEDICAL_LOT_SEQ",
        allocationSize = 1
)
public class MedicalLot extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "medical_lot_seq_gen")
    @Column(name = "MEDICAL_LOT_ID")
    private Long medicalLotId;

    @Column(name = "INSTITUTION_CODE", nullable = false, length = 300)
    private String institutionCode;

    @Column(name = "INSTITUTION_NAME", nullable = false, length = 300)
    private String institutionName;

    @Column(name = "INSTITUTION_TYPE", length = 120)
    private String institutionType;

    @Column(name = "SIDO_NAME", length = 80)
    private String sidoName;

    @Column(name = "SIGUNGU_NAME", length = 120)
    private String sigunguName;

    @Column(name = "REGION_ADDRESS", length = 220)
    private String regionAddress;

    @Column(name = "ROAD_ADDRESS", length = 500)
    private String roadAddress;

    @Column(name = "DEPARTMENT_NAME", length = 200)
    private String departmentName;

    @Column(name = "OPENED_AT")
    private LocalDate openedAt;

    @Column(name = "PRIMARY_EQUIPMENT_CATEGORY", length = 160)
    private String primaryEquipmentCategory;

    @Column(name = "PRIMARY_EQUIPMENT_CATEGORY_CODE", length = 40)
    private String primaryEquipmentCategoryCode;

    @Column(name = "EQUIPMENT_TYPE_COUNT")
    private Integer equipmentTypeCount;

    @Column(name = "MODEL_COUNT")
    private Integer modelCount;

    @Column(name = "TOTAL_EQUIPMENT_COUNT")
    private Integer totalEquipmentCount;

    @Column(name = "LATITUDE")
    private Double latitude;

    @Column(name = "LONGITUDE")
    private Double longitude;
}
