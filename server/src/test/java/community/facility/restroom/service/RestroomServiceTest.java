package community.facility.restroom.service;

import community.facility.restroom.entity.RestroomLot;
import community.facility.restroom.repository.RestroomLotRepository;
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

class RestroomServiceTest {

    @Test
    void normalizeKeywordCompactsWhitespaceAndCapsLength() {
        assertThat(RestroomService.normalizeKeyword("  Public   Toilet  ")).isEqualTo("public toilet");
        assertThat(RestroomService.normalizeKeyword("   ")).isNull();

        String longKeyword = "a".repeat(RestroomService.LOT_KEYWORD_MAX_LENGTH + 20);
        assertThat(RestroomService.normalizeKeyword(longKeyword))
                .hasSize(RestroomService.LOT_KEYWORD_MAX_LENGTH);
    }

    @Test
    void searchLotsUsesBoundedCandidateWindowBeforeInMemoryDistanceSort() {
        RestroomLotRepository repository = mock(RestroomLotRepository.class);
        RestroomService service = new RestroomService(repository, mock(RestroomCoordinateBackfillService.class));
        RestroomLot lot = restroomLot(37.5665d, 126.9780d);
        PageRequest firstThousandCandidates = PageRequest.of(0, 1000);
        when(repository.searchInRadius(
                isNull(),
                isNull(),
                eq(37.5665d),
                eq(126.9780d),
                anyDouble(),
                anyDouble(),
                anyDouble(),
                anyDouble(),
                eq(firstThousandCandidates)
        )).thenReturn(List.of(lot));

        service.searchLots(37.5665d, 126.9780d, 3.0d, "all", null, "distance", 200);

        verify(repository).searchInRadius(
                isNull(),
                isNull(),
                eq(37.5665d),
                eq(126.9780d),
                anyDouble(),
                anyDouble(),
                anyDouble(),
                anyDouble(),
                eq(firstThousandCandidates)
        );
    }

    private RestroomLot restroomLot(double latitude, double longitude) {
        RestroomLot lot = new RestroomLot();
        lot.setManagementNo("R-1");
        lot.setRestroomName("테스트 화장실");
        lot.setLatitude(latitude);
        lot.setLongitude(longitude);
        return lot;
    }
}
