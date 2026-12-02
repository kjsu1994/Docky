package community.facility.medical.repository;

import community.facility.medical.entity.MedicalGeocodeCache;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MedicalGeocodeCacheRepository extends JpaRepository<MedicalGeocodeCache, Long> {
    Optional<MedicalGeocodeCache> findByAddressHash(String addressHash);
}
