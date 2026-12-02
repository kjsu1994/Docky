package community.facility.parking.service;

import community.facility.parking.entity.ParkingLot;
import community.facility.parking.repository.ParkingLotRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ParkingServiceTest {

    @Test
    void normalizeKeywordCompactsWhitespaceAndCapsLength() {
        assertThat(ParkingService.normalizeKeyword("  Seoul   PARK  ")).isEqualTo("seoul park");
        assertThat(ParkingService.normalizeKeyword("   ")).isNull();

        String longKeyword = "a".repeat(ParkingService.LOT_KEYWORD_MAX_LENGTH + 20);
        assertThat(ParkingService.normalizeKeyword(longKeyword))
                .hasSize(ParkingService.LOT_KEYWORD_MAX_LENGTH);
    }

    @Test
    void searchLotsUsesBoundedCandidateWindowBeforeInMemoryDistanceSort() {
        ParkingLotRepository repository = mock(ParkingLotRepository.class);
        ParkingService service = new ParkingService(repository, mock(ParkingCoordinateBackfillService.class));
        ParkingLot lot = parkingLot(37.5665d, 126.9780d);
        PageRequest firstThousandCandidates = PageRequest.of(0, 1000);
        when(repository.searchInRadius(
                isNull(),
                eq(false),
                eq(37.5665d),
                eq(126.9780d),
                anyDouble(),
                anyDouble(),
                anyDouble(),
                anyDouble(),
                eq(firstThousandCandidates)
        )).thenReturn(List.of(lot));

        service.searchLots(37.5665d, 126.9780d, 3.0d, false, null, "distance", 200);

        verify(repository).searchInRadius(
                isNull(),
                eq(false),
                eq(37.5665d),
                eq(126.9780d),
                anyDouble(),
                anyDouble(),
                anyDouble(),
                anyDouble(),
                eq(firstThousandCandidates)
        );
    }

    private ParkingLot parkingLot(double latitude, double longitude) {
        ParkingLot lot = new ParkingLot();
        lot.setManagementNo("P-1");
        lot.setParkingName("테스트 주차장");
        lot.setLatitude(latitude);
        lot.setLongitude(longitude);
        return lot;
    }
}
