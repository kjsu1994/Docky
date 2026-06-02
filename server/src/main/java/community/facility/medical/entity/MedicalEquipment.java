package community.facility.medical.entity;

import community.config.AuditingFields;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(
        name = "MEDICAL_EQUIPMENT_TB",
        indexes = {
                @Index(
                        name = "idx_med_equip_lot_detail",
                        columnList = "MEDICAL_LOT_ID, EQUIPMENT_CATEGORY_NAME, EQUIPMENT_TYPE_NAME, MODEL_NAME, MEDICAL_EQUIPMENT_ID"
                )
        }
)
@SequenceGenerator(
        name = "medical_equipment_seq_gen",
        sequenceName = "MEDICAL_EQUIPMENT_SEQ",
        allocationSize = 1
)
public class MedicalEquipment extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "medical_equipment_seq_gen")
    @Column(name = "MEDICAL_EQUIPMENT_ID")
    private Long medicalEquipmentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "MEDICAL_LOT_ID", nullable = false)
    private MedicalLot medicalLot;

    @Column(name = "INSTITUTION_CODE", nullable = false, length = 300)
    private String institutionCode;

    @Column(name = "EQUIPMENT_CATEGORY_NAME", length = 160)
    private String equipmentCategoryName;

    @Column(name = "EQUIPMENT_CATEGORY_CODE", length = 40)
    private String equipmentCategoryCode;

    @Column(name = "EQUIPMENT_TYPE_NAME", length = 240)
    private String equipmentTypeName;

    @Column(name = "EQUIPMENT_TYPE_CODE", length = 40)
    private String equipmentTypeCode;

    @Column(name = "MODEL_NAME", length = 500)
    private String modelName;

    @Column(name = "PERMIT_NO", length = 120)
    private String permitNo;

    @Column(name = "EQUIPMENT_COUNT")
    private Integer equipmentCount;
}
