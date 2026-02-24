package community.parking.repository;

import community.parking.entity.ParkingLot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ParkingLotRepository extends JpaRepository<ParkingLot, Long> {

    @Query("select p from ParkingLot p " +
            "where (:keyword is null " +
            "or lower(p.parkingName) like lower(concat('%', :keyword, '%')) " +
            "or lower(coalesce(p.roadAddress, '')) like lower(concat('%', :keyword, '%')) " +
            "or lower(coalesce(p.lotAddress, '')) like lower(concat('%', :keyword, '%'))) " +
            "and (:paidOnly = false or p.feeInfo = '유료') " +
            "and p.latitude between :minLat and :maxLat " +
            "and p.longitude between :minLng and :maxLng")
    List<ParkingLot> searchInRadius(@Param("keyword") String keyword,
                                    @Param("paidOnly") boolean paidOnly,
                                    @Param("minLat") double minLat,
                                    @Param("maxLat") double maxLat,
                                    @Param("minLng") double minLng,
                                    @Param("maxLng") double maxLng);
}
