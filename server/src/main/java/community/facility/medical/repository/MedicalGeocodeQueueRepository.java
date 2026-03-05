package community.facility.medical.repository;

import community.facility.medical.entity.MedicalGeocodeQueue;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MedicalGeocodeQueueRepository extends JpaRepository<MedicalGeocodeQueue, Long> {
    long countByStatus(String status);

    @Query("select q from MedicalGeocodeQueue q where q.status = :status order by q.medicalGeocodeQueueId asc")
    List<MedicalGeocodeQueue> findByStatus(@Param("status") String status, Pageable pageable);
}
