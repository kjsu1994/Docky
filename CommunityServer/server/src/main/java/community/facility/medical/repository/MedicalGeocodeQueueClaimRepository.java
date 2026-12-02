package community.facility.medical.repository;

import community.facility.medical.entity.MedicalGeocodeQueue;

import java.time.LocalDateTime;
import java.util.List;

public interface MedicalGeocodeQueueClaimRepository {
    List<MedicalGeocodeQueue> claimForDistributedProcessing(int batchSize,
                                                            int maxAttempts,
                                                            String workerId,
                                                            LocalDateTime leaseUntil);
}
