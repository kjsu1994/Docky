package community.facility.parking.repository;

import community.facility.parking.entity.ParkingLot;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ParkingLotRepository extends JpaRepository<ParkingLot, Long> {

    @Query("select p from ParkingLot p " +
            "where (:keyword is null " +
            "or lower(p.parkingName) like lower(concat('%', :keyword, '%'))) " +
            "and (:paidOnly = false or p.feeInfo = '유료') " +
            "and p.latitude between :minLat and :maxLat " +
            "and p.longitude between :minLng and :maxLng " +
            "order by ((p.latitude - :latitude) * (p.latitude - :latitude) " +
            "+ (p.longitude - :longitude) * (p.longitude - :longitude)) asc")
    List<ParkingLot> searchInRadius(@Param("keyword") String keyword,
                                    @Param("paidOnly") boolean paidOnly,
                                    @Param("latitude") double latitude,
                                    @Param("longitude") double longitude,
                                    @Param("minLat") double minLat,
                                    @Param("maxLat") double maxLat,
                                    @Param("minLng") double minLng,
                                    @Param("maxLng") double maxLng,
                                    Pageable pageable);

    @Query("select p.parkingLotId from ParkingLot p " +
            "where (p.latitude is null or p.longitude is null) " +
            "and p.parkingLotId > :lastId " +
            "order by p.parkingLotId asc")
    List<Long> findMissingCoordinateIdsAfter(@Param("lastId") Long lastId, Pageable pageable);

    @Query("select count(p) from ParkingLot p where (p.latitude is null or p.longitude is null)")
    long countMissingCoordinateRows();
}
