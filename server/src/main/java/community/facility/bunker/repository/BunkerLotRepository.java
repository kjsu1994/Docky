package community.facility.bunker.repository;

import community.facility.bunker.entity.BunkerLot;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BunkerLotRepository extends JpaRepository<BunkerLot, Long> {

    @Query("select b from BunkerLot b " +
            "where b.latitude between :minLat and :maxLat " +
            "and b.longitude between :minLng and :maxLng")
    List<BunkerLot> searchInRadius(@Param("minLat") double minLat,
                                   @Param("maxLat") double maxLat,
                                   @Param("minLng") double minLng,
                                   @Param("maxLng") double maxLng);

    @Query("select b.bunkerLotId from BunkerLot b " +
            "where (b.latitude is null or b.longitude is null) " +
            "and b.bunkerLotId > :lastId " +
            "order by b.bunkerLotId asc")
    List<Long> findMissingCoordinateIdsAfter(@Param("lastId") Long lastId, Pageable pageable);

    @Query("select count(b) from BunkerLot b where (b.latitude is null or b.longitude is null)")
    long countMissingCoordinateRows();
}
