package community.common.location.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LocationSearchServiceTest {

    @Test
    void normalizeExternalQueryCompactsWhitespaceAndCapsAddressLength() {
        StringBuilder longAddress = new StringBuilder("  서울시청   ");
        for (int i = 0; i < 140; i++) {
            longAddress.append('A');
        }

        String normalized = LocationSearchService.normalizeExternalQuery(
                longAddress.toString(),
                "",
                LocationSearchService.MAX_ADDRESS_QUERY_LENGTH
        );

        assertThat(normalized).startsWith("서울시청 A");
        assertThat(normalized).hasSize(LocationSearchService.MAX_ADDRESS_QUERY_LENGTH);
    }

    @Test
    void normalizeExternalQueryUsesFallbackForBlankNearbyKeyword() {
        String normalized = LocationSearchService.normalizeExternalQuery(
                "   ",
                "편의점",
                LocationSearchService.MAX_PLACE_KEYWORD_LENGTH
        );

        assertThat(normalized).isEqualTo("편의점");
    }

    @Test
    void normalizeNearbyBoundsClampServiceInternalRadiusAndLimit() {
        assertThat(LocationSearchService.normalizeNearbyRadiusKm(Double.NaN)).isEqualTo(3.0d);
        assertThat(LocationSearchService.normalizeNearbyRadiusKm(0.0d)).isEqualTo(1.0d);
        assertThat(LocationSearchService.normalizeNearbyRadiusKm(99.0d)).isEqualTo(30.0d);

        assertThat(LocationSearchService.normalizeNearbyLimit(0)).isEqualTo(20);
        assertThat(LocationSearchService.normalizeNearbyLimit(5000)).isEqualTo(50);
    }

    @Test
    void normalizeNearbyFetchSizeKeepsGeocodeCandidateWorkBounded() {
        assertThat(LocationSearchService.normalizeNearbyFetchSize(1)).isEqualTo(10);
        assertThat(LocationSearchService.normalizeNearbyFetchSize(20)).isEqualTo(40);
        assertThat(LocationSearchService.normalizeNearbyFetchSize(5000)).isEqualTo(50);
    }
}
