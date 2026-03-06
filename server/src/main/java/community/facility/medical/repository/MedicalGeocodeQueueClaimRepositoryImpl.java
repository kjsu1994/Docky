package community.facility.medical.repository;

import community.facility.medical.entity.MedicalGeocodeQueue;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Repository
public class MedicalGeocodeQueueClaimRepositoryImpl implements MedicalGeocodeQueueClaimRepository {
    @PersistenceContext
    private EntityManager entityManager;

    @Override
    @Transactional
    public List<MedicalGeocodeQueue> claimForDistributedProcessing(int batchSize,
                                                                   int maxAttempts,
                                                                   String workerId,
                                                                   LocalDateTime leaseUntil) {
        if (batchSize <= 0) {
            return List.of();
        }

        @SuppressWarnings("unchecked")
        List<Number> idRows = entityManager.createNativeQuery(
                        "SELECT MEDICAL_GEOCODE_QUEUE_ID " +
                                "FROM MEDICAL_GEOCODE_QUEUE_TB " +
                                "WHERE (STATUS = 'PENDING' " +
                                "   OR (STATUS = 'FAILED' AND NVL(ATTEMPT_COUNT, 0) < :maxAttempts) " +
                                "   OR (STATUS = 'PROCESSING' AND (LEASED_UNTIL IS NULL OR LEASED_UNTIL < SYSTIMESTAMP))) " +
                                "ORDER BY MEDICAL_GEOCODE_QUEUE_ID " +
                                "FOR UPDATE SKIP LOCKED")
                .setParameter("maxAttempts", Math.max(1, maxAttempts))
                .setMaxResults(batchSize)
                .getResultList();

        if (idRows.isEmpty()) {
            return List.of();
        }

        List<Long> ids = new ArrayList<>();
        for (Number row : idRows) {
            if (row != null) {
                ids.add(row.longValue());
            }
        }
        if (ids.isEmpty()) {
            return List.of();
        }

        List<MedicalGeocodeQueue> claimedRows = entityManager.createQuery(
                        "select q from MedicalGeocodeQueue q join fetch q.medicalLot where q.medicalGeocodeQueueId in :ids",
                        MedicalGeocodeQueue.class)
                .setParameter("ids", ids)
                .getResultList();

        for (MedicalGeocodeQueue queue : claimedRows) {
            queue.setStatus("PROCESSING");
            queue.setLeasedBy(workerId);
            queue.setLeasedUntil(leaseUntil);
        }
        entityManager.flush();

        return claimedRows.stream()
                .sorted(Comparator.comparing(MedicalGeocodeQueue::getMedicalGeocodeQueueId))
                .collect(Collectors.toList());
    }
}
