package community.facility.restroom.repository;

import community.facility.restroom.entity.RestroomLot;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RestroomLotRepository extends JpaRepository<RestroomLot, Long> {

    @Query("select r from RestroomLot r " +
            "where (:keyword is null " +
            "or lower(r.restroomName) like lower(concat('%', :keyword, '%'))) " +
            "and (:restroomType is null or r.restroomType = :restroomType) " +
            "and r.latitude between :minLat and :maxLat " +
            "and r.longitude between :minLng and :maxLng " +
            "order by ((r.latitude - :latitude) * (r.latitude - :latitude) " +
            "+ (r.longitude - :longitude) * (r.longitude - :longitude)) asc")
    List<RestroomLot> searchInRadius(@Param("keyword") String keyword,
                                     @Param("restroomType") String restroomType,
                                     @Param("latitude") double latitude,
                                     @Param("longitude") double longitude,
                                     @Param("minLat") double minLat,
                                     @Param("maxLat") double maxLat,
                                     @Param("minLng") double minLng,
                                     @Param("maxLng") double maxLng,
                                     Pageable pageable);

    @Query("select r.restroomLotId from RestroomLot r " +
            "where (r.latitude is null or r.longitude is null) " +
            "and r.restroomLotId > :lastId " +
            "order by r.restroomLotId asc")
    List<Long> findMissingCoordinateIdsAfter(@Param("lastId") Long lastId, Pageable pageable);

    @Query("select count(r) from RestroomLot r where (r.latitude is null or r.longitude is null)")
    long countMissingCoordinateRows();
}
