package community.facility;

import community.facility.bunker.entity.BunkerLot;
import community.facility.bunker.repository.BunkerLotRepository;
import community.facility.library.entity.LibraryLot;
import community.facility.library.repository.LibraryLotRepository;
import community.facility.parking.entity.ParkingLot;
import community.facility.parking.repository.ParkingLotRepository;
import community.facility.restroom.entity.RestroomLot;
import community.facility.restroom.repository.RestroomLotRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class FacilityMissingCoordinateRepositoryTest {

    @Autowired
    private ParkingLotRepository parkingLotRepository;

    @Autowired
    private LibraryLotRepository libraryLotRepository;

    @Autowired
    private BunkerLotRepository bunkerLotRepository;

    @Autowired
    private RestroomLotRepository restroomLotRepository;

    @Test
    void parkingMissingCoordinateIdsAreFetchedByCursorPage() {
        parkingLotRepository.saveAll(List.of(
                parkingLot("P-001", "완료 주차장", 37.51d, 127.01d),
                parkingLot("P-002", "위도 누락 주차장", null, 127.02d),
                parkingLot("P-003", "경도 누락 주차장", 37.53d, null)
        ));
        parkingLotRepository.flush();

        List<Long> firstPage = parkingLotRepository.findMissingCoordinateIdsAfter(0L, PageRequest.of(0, 1));
        assertThat(firstPage).hasSize(1);

        List<Long> secondPage = parkingLotRepository.findMissingCoordinateIdsAfter(firstPage.get(0), PageRequest.of(0, 1));
        assertThat(secondPage).hasSize(1);
        assertThat(secondPage.get(0)).isGreaterThan(firstPage.get(0));

        List<Long> done = parkingLotRepository.findMissingCoordinateIdsAfter(secondPage.get(0), PageRequest.of(0, 1));
        assertThat(done).isEmpty();
    }

    @Test
    void libraryMissingCoordinateIdsAreFetchedByCursorPage() {
        libraryLotRepository.saveAll(List.of(
                libraryLot("완료 도서관", 37.51d, 127.01d),
                libraryLot("위도 누락 도서관", null, 127.02d),
                libraryLot("경도 누락 도서관", 37.53d, null)
        ));
        libraryLotRepository.flush();

        List<Long> firstPage = libraryLotRepository.findMissingCoordinateIdsAfter(0L, PageRequest.of(0, 1));
        assertThat(firstPage).hasSize(1);

        List<Long> secondPage = libraryLotRepository.findMissingCoordinateIdsAfter(firstPage.get(0), PageRequest.of(0, 1));
        assertThat(secondPage).hasSize(1);
        assertThat(secondPage.get(0)).isGreaterThan(firstPage.get(0));

        List<Long> done = libraryLotRepository.findMissingCoordinateIdsAfter(secondPage.get(0), PageRequest.of(0, 1));
        assertThat(done).isEmpty();
    }

    @Test
    void bunkerMissingCoordinateIdsAreFetchedByCursorPage() {
        bunkerLotRepository.saveAll(List.of(
                bunkerLot("B-001", "완료 대피소", 37.51d, 127.01d),
                bunkerLot("B-002", "위도 누락 대피소", null, 127.02d),
                bunkerLot("B-003", "경도 누락 대피소", 37.53d, null)
        ));
        bunkerLotRepository.flush();

        List<Long> firstPage = bunkerLotRepository.findMissingCoordinateIdsAfter(0L, PageRequest.of(0, 1));
        assertThat(firstPage).hasSize(1);

        List<Long> secondPage = bunkerLotRepository.findMissingCoordinateIdsAfter(firstPage.get(0), PageRequest.of(0, 1));
        assertThat(secondPage).hasSize(1);
        assertThat(secondPage.get(0)).isGreaterThan(firstPage.get(0));

        List<Long> done = bunkerLotRepository.findMissingCoordinateIdsAfter(secondPage.get(0), PageRequest.of(0, 1));
        assertThat(done).isEmpty();
    }

    @Test
    void restroomMissingCoordinateIdsAreFetchedByCursorPage() {
        restroomLotRepository.saveAll(List.of(
                restroomLot("R-001", "완료 화장실", 37.51d, 127.01d),
                restroomLot("R-002", "위도 누락 화장실", null, 127.02d),
                restroomLot("R-003", "경도 누락 화장실", 37.53d, null)
        ));
        restroomLotRepository.flush();

        List<Long> firstPage = restroomLotRepository.findMissingCoordinateIdsAfter(0L, PageRequest.of(0, 1));
        assertThat(firstPage).hasSize(1);

        List<Long> secondPage = restroomLotRepository.findMissingCoordinateIdsAfter(firstPage.get(0), PageRequest.of(0, 1));
        assertThat(secondPage).hasSize(1);
        assertThat(secondPage.get(0)).isGreaterThan(firstPage.get(0));

        List<Long> done = restroomLotRepository.findMissingCoordinateIdsAfter(secondPage.get(0), PageRequest.of(0, 1));
        assertThat(done).isEmpty();
    }

    private ParkingLot parkingLot(String managementNo, String name, Double latitude, Double longitude) {
        ParkingLot lot = new ParkingLot();
        lot.setManagementNo(managementNo);
        lot.setParkingName(name);
        lot.setLatitude(latitude);
        lot.setLongitude(longitude);
        return lot;
    }

    private LibraryLot libraryLot(String name, Double latitude, Double longitude) {
        LibraryLot lot = new LibraryLot();
        lot.setLibraryName(name);
        lot.setLatitude(latitude);
        lot.setLongitude(longitude);
        return lot;
    }

    private BunkerLot bunkerLot(String managementNo, String name, Double latitude, Double longitude) {
        BunkerLot lot = new BunkerLot();
        lot.setManagementNo(managementNo);
        lot.setFacilityName(name);
        lot.setLatitude(latitude);
        lot.setLongitude(longitude);
        return lot;
    }

    private RestroomLot restroomLot(String managementNo, String name, Double latitude, Double longitude) {
        RestroomLot lot = new RestroomLot();
        lot.setManagementNo(managementNo);
        lot.setRestroomName(name);
        lot.setLatitude(latitude);
        lot.setLongitude(longitude);
        return lot;
    }
}
