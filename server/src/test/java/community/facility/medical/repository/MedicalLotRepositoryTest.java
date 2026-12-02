package community.facility.medical.repository;

import community.facility.medical.entity.MedicalLot;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class MedicalLotRepositoryTest {

    @Autowired
    private MedicalLotRepository medicalLotRepository;

    @Test
    void findExistingCoordinatesByInstitutionCodeInReturnsOnlyRequestedReusableCoordinateColumns() {
        medicalLotRepository.save(lot("A001", "좌표 있음", 37.51d, 127.01d));
        medicalLotRepository.save(lot("A002", "좌표 없음", null, null));
        medicalLotRepository.flush();

        List<MedicalLotRepository.InstitutionCoordinateProjection> rows =
                medicalLotRepository.findExistingCoordinatesByInstitutionCodeIn(List.of("A001", "A002"));

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getInstitutionCode()).isEqualTo("A001");
        assertThat(rows.get(0).getLatitude()).isEqualTo(37.51d);
        assertThat(rows.get(0).getLongitude()).isEqualTo(127.01d);
    }

    @Test
    void findExistingCoordinatesByInstitutionCodeInDoesNotScanUnrequestedCodes() {
        medicalLotRepository.save(lot("C001", "requested", 37.51d, 127.01d));
        medicalLotRepository.save(lot("C002", "unrequested", 37.52d, 127.02d));
        medicalLotRepository.flush();

        List<MedicalLotRepository.InstitutionCoordinateProjection> rows =
                medicalLotRepository.findExistingCoordinatesByInstitutionCodeIn(List.of("C001"));

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getInstitutionCode()).isEqualTo("C001");
    }

    @Test
    void joinableMissingCoordinateLotsAreFetchedByCursorPage() {
        MedicalLot complete = lot("B001", "좌표 완료", 37.51d, 127.01d);
        complete.setRoadAddress("서울시 중구 세종대로 110");
        MedicalLot missingLatitude = lot("B002", "위도 누락", null, 127.02d);
        missingLatitude.setRoadAddress("서울시 중구 을지로 1");
        MedicalLot missingLongitude = lot("B003", "경도 누락", 37.53d, null);
        missingLongitude.setRoadAddress("서울시 종로구 종로 1");
        MedicalLot noAddress = lot("B004", "주소 누락", null, null);
        medicalLotRepository.saveAll(List.of(complete, missingLatitude, missingLongitude, noAddress));
        medicalLotRepository.flush();

        assertThat(medicalLotRepository.countJoinableLotsMissingCoordinate()).isEqualTo(2);

        List<MedicalLot> firstPage = medicalLotRepository.findJoinableLotsMissingCoordinateAfter(0L, PageRequest.of(0, 1));
        assertThat(firstPage).hasSize(1);

        List<MedicalLot> secondPage = medicalLotRepository.findJoinableLotsMissingCoordinateAfter(
                firstPage.get(0).getMedicalLotId(),
                PageRequest.of(0, 1)
        );
        assertThat(secondPage).hasSize(1);
        assertThat(secondPage.get(0).getMedicalLotId()).isGreaterThan(firstPage.get(0).getMedicalLotId());

        List<MedicalLot> done = medicalLotRepository.findJoinableLotsMissingCoordinateAfter(
                secondPage.get(0).getMedicalLotId(),
                PageRequest.of(0, 1)
        );
        assertThat(done).isEmpty();
    }

    private MedicalLot lot(String institutionCode, String institutionName, Double latitude, Double longitude) {
        MedicalLot lot = new MedicalLot();
        lot.setInstitutionCode(institutionCode);
        lot.setInstitutionName(institutionName);
        lot.setLatitude(latitude);
        lot.setLongitude(longitude);
        return lot;
    }
}
