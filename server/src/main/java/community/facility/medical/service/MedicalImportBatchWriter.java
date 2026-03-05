package community.facility.medical.service;

import community.facility.medical.entity.MedicalEquipment;
import community.facility.medical.entity.MedicalGeocodeQueue;
import community.facility.medical.entity.MedicalLot;
import community.facility.medical.repository.MedicalEquipmentRepository;
import community.facility.medical.repository.MedicalGeocodeQueueRepository;
import community.facility.medical.repository.MedicalLotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MedicalImportBatchWriter {
    private final MedicalLotRepository medicalLotRepository;
    private final MedicalEquipmentRepository medicalEquipmentRepository;
    private final MedicalGeocodeQueueRepository medicalGeocodeQueueRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void clearAll() {
        medicalGeocodeQueueRepository.deleteAllInBatch();
        medicalEquipmentRepository.deleteAllInBatch();
        medicalLotRepository.deleteAllInBatch();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void clearGeocodeQueue() {
        medicalGeocodeQueueRepository.deleteAllInBatch();
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<MedicalLot> saveLotsChunk(List<MedicalLot> chunk) {
        return medicalLotRepository.saveAll(chunk);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveEquipmentChunk(List<MedicalEquipment> chunk) {
        medicalEquipmentRepository.saveAll(chunk);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveEquipmentSingle(MedicalEquipment row) {
        medicalEquipmentRepository.save(row);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<MedicalGeocodeQueue> saveGeocodeQueueChunk(List<MedicalGeocodeQueue> chunk) {
        return medicalGeocodeQueueRepository.saveAll(chunk);
    }
}
