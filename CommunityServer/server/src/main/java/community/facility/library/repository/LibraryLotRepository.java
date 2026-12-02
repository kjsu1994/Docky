package community.facility.library.repository;

import community.facility.library.entity.LibraryLot;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface LibraryLotRepository extends JpaRepository<LibraryLot, Long> {

    @Query("select l from LibraryLot l " +
            "where l.latitude between :minLat and :maxLat " +
            "and l.longitude between :minLng and :maxLng " +
            "order by ((l.latitude - :latitude) * (l.latitude - :latitude) " +
            "+ (l.longitude - :longitude) * (l.longitude - :longitude)) asc")
    List<LibraryLot> searchInRadius(@Param("latitude") double latitude,
                                    @Param("longitude") double longitude,
                                    @Param("minLat") double minLat,
                                    @Param("maxLat") double maxLat,
                                    @Param("minLng") double minLng,
                                    @Param("maxLng") double maxLng,
                                    Pageable pageable);

    @Query("select l.libraryLotId from LibraryLot l " +
            "where (l.latitude is null or l.longitude is null) " +
            "and l.libraryLotId > :lastId " +
            "order by l.libraryLotId asc")
    List<Long> findMissingCoordinateIdsAfter(@Param("lastId") Long lastId, Pageable pageable);

    @Query("select count(l) from LibraryLot l where (l.latitude is null or l.longitude is null)")
    long countMissingCoordinateRows();
}
