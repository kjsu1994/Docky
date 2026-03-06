package community.facility.medical.repository;

import community.facility.medical.entity.MedicalGeocodeQueue;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MedicalGeocodeQueueRepository extends JpaRepository<MedicalGeocodeQueue, Long>, MedicalGeocodeQueueClaimRepository {
    long countByStatus(String status);

    @Query("select count(q) from MedicalGeocodeQueue q " +
            "where q.status = :status and coalesce(q.attemptCount, 0) < :maxAttempts")
    long countRetryableByStatus(@Param("status") String status, @Param("maxAttempts") int maxAttempts);

    @Query("select q from MedicalGeocodeQueue q where q.status = :status order by q.medicalGeocodeQueueId asc")
    List<MedicalGeocodeQueue> findByStatus(@Param("status") String status, Pageable pageable);

    @Query("select q from MedicalGeocodeQueue q " +
            "where q.status = :status and coalesce(q.attemptCount, 0) < :maxAttempts " +
            "order by q.medicalGeocodeQueueId asc")
    List<MedicalGeocodeQueue> findRetryableByStatus(@Param("status") String status,
                                                    @Param("maxAttempts") int maxAttempts,
                                                    Pageable pageable);

    @Query("select count(q) from MedicalGeocodeQueue q where q.status = 'PROCESSING' and q.leasedUntil is not null and q.leasedUntil >= CURRENT_TIMESTAMP")
    long countActiveProcessingLease();

    @Query("select count(q) from MedicalGeocodeQueue q " +
            "where q.status = 'PENDING' or (q.status = 'FAILED' and coalesce(q.attemptCount, 0) < :maxAttempts) " +
            "or (q.status = 'PROCESSING' and (q.leasedUntil is null or q.leasedUntil < CURRENT_TIMESTAMP))")
    long countClaimableForDistributed(@Param("maxAttempts") int maxAttempts);
}
