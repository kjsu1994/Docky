package community.facility.medical.repository;

import community.facility.medical.entity.MedicalEquipment;
import community.facility.medical.entity.MedicalLot;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class MedicalEquipmentRepositoryTest {

    @Autowired
    private MedicalLotRepository medicalLotRepository;

    @Autowired
    private MedicalEquipmentRepository medicalEquipmentRepository;

    @Test
    void detailEquipmentReadIsCountedPageableAndStable() {
        MedicalLot lot = medicalLotRepository.save(lot("E001", "detail hospital"));
        MedicalLot otherLot = medicalLotRepository.save(lot("E002", "other hospital"));
        MedicalEquipment laterSameKey = equipment(lot, "CT", "C0101", "Model-A");
        MedicalEquipment otherCategory = equipment(lot, "MRI", "M0101", "Model-C");
        MedicalEquipment firstByModel = equipment(lot, "CT", "C0101", "Model-0");
        MedicalEquipment firstSameKey = equipment(lot, "CT", "C0101", "Model-A");
        MedicalEquipment otherHospital = equipment(otherLot, "CT", "C0101", "Model-0");
        medicalEquipmentRepository.saveAll(List.of(
                laterSameKey,
                otherCategory,
                firstByModel,
                firstSameKey,
                otherHospital
        ));
        medicalEquipmentRepository.flush();

        List<MedicalEquipment> firstPage = medicalEquipmentRepository.findByMedicalLotId(
                lot.getMedicalLotId(),
                PageRequest.of(0, 3)
        );

        assertThat(medicalEquipmentRepository.countByMedicalLotMedicalLotId(lot.getMedicalLotId())).isEqualTo(4);
        assertThat(firstPage).hasSize(3);
        assertThat(firstPage)
                .extracting(MedicalEquipment::getModelName)
                .containsExactly("Model-0", "Model-A", "Model-A");
        assertThat(firstPage.get(1).getMedicalEquipmentId()).isLessThan(firstPage.get(2).getMedicalEquipmentId());
        assertThat(firstPage)
                .extracting(equipment -> equipment.getMedicalLot().getMedicalLotId())
                .containsOnly(lot.getMedicalLotId());
    }

    @Test
    void medicalEquipmentDetailIndexStaysAlignedWithMigration() throws Exception {
        Table table = MedicalEquipment.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name))
                .contains("idx_med_equip_lot_detail");
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList))
                .contains("MEDICAL_LOT_ID, EQUIPMENT_CATEGORY_NAME, EQUIPMENT_TYPE_NAME, MODEL_NAME, MEDICAL_EQUIPMENT_ID");

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_MED_EQUIP_LOT_DETAIL")
                .containsIgnoringCase("MEDICAL_LOT_ID")
                .containsIgnoringCase("EQUIPMENT_CATEGORY_NAME")
                .containsIgnoringCase("EQUIPMENT_TYPE_NAME")
                .containsIgnoringCase("MODEL_NAME")
                .containsIgnoringCase("MEDICAL_EQUIPMENT_ID");
    }

    private MedicalLot lot(String institutionCode, String institutionName) {
        MedicalLot lot = new MedicalLot();
        lot.setInstitutionCode(institutionCode);
        lot.setInstitutionName(institutionName);
        return lot;
    }

    private MedicalEquipment equipment(MedicalLot lot,
                                       String categoryName,
                                       String typeName,
                                       String modelName) {
        MedicalEquipment equipment = new MedicalEquipment();
        equipment.setMedicalLot(lot);
        equipment.setInstitutionCode(lot.getInstitutionCode());
        equipment.setEquipmentCategoryName(categoryName);
        equipment.setEquipmentTypeName(typeName);
        equipment.setModelName(modelName);
        equipment.setPermitNo("permit-" + modelName);
        equipment.setEquipmentCount(1);
        return equipment;
    }
}

