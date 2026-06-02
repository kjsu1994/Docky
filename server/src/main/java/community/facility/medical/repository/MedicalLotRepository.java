package community.facility.medical.repository;

import community.facility.medical.entity.MedicalLot;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MedicalLotRepository extends JpaRepository<MedicalLot, Long> {

    interface InstitutionCoordinateProjection {
        String getInstitutionCode();
        Double getLatitude();
        Double getLongitude();
    }

    @Query("select m from MedicalLot m " +
            "where m.latitude between :minLat and :maxLat " +
            "and m.longitude between :minLng and :maxLng " +
            "order by ((m.latitude - :latitude) * (m.latitude - :latitude) " +
            "+ (m.longitude - :longitude) * (m.longitude - :longitude)) asc")
    List<MedicalLot> searchInRadius(@Param("latitude") double latitude,
                                    @Param("longitude") double longitude,
                                    @Param("minLat") double minLat,
                                    @Param("maxLat") double maxLat,
                                    @Param("minLng") double minLng,
                                    @Param("maxLng") double maxLng,
                                    Pageable pageable);

    @Query("select count(m) from MedicalLot m")
    long countAllLots();

    @Query("select m.institutionCode as institutionCode, m.latitude as latitude, m.longitude as longitude " +
            "from MedicalLot m " +
            "where m.institutionCode is not null and length(trim(m.institutionCode)) > 0 " +
            "and m.institutionCode in :institutionCodes " +
            "and m.latitude is not null and m.longitude is not null")
    List<InstitutionCoordinateProjection> findExistingCoordinatesByInstitutionCodeIn(
            @Param("institutionCodes") List<String> institutionCodes);

    @Query("select count(m) from MedicalLot m " +
            "where m.roadAddress is not null and length(trim(m.roadAddress)) > 0")
    long countLotsJoinableByLocationCsv();

    @Query("select count(m) from MedicalLot m " +
            "where m.roadAddress is not null and length(trim(m.roadAddress)) > 0 " +
            "and m.latitude is not null and m.longitude is not null")
    long countJoinableLotsWithCoordinate();

    @Query("select m from MedicalLot m " +
            "where m.roadAddress is not null and length(trim(m.roadAddress)) > 0 " +
            "and (m.latitude is null or m.longitude is null) " +
            "and m.medicalLotId > :lastId " +
            "order by m.medicalLotId asc")
    List<MedicalLot> findJoinableLotsMissingCoordinateAfter(@Param("lastId") Long lastId, Pageable pageable);

    @Query("select count(m) from MedicalLot m " +
            "where m.roadAddress is not null and length(trim(m.roadAddress)) > 0 " +
            "and (m.latitude is null or m.longitude is null)")
    long countJoinableLotsMissingCoordinate();
}
