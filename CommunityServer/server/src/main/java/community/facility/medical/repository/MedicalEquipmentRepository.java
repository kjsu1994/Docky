package community.facility.medical.repository;

import community.facility.medical.entity.MedicalEquipment;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MedicalEquipmentRepository extends JpaRepository<MedicalEquipment, Long> {

    @Query("select e from MedicalEquipment e " +
            "where e.medicalLot.medicalLotId = :medicalLotId " +
            "order by e.equipmentCategoryName asc, e.equipmentTypeName asc, e.modelName asc, e.medicalEquipmentId asc")
    List<MedicalEquipment> findByMedicalLotId(@Param("medicalLotId") Long medicalLotId, Pageable pageable);

    long countByMedicalLotMedicalLotId(Long medicalLotId);
}
