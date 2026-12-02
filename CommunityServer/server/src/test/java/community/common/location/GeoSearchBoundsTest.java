package community.common.location;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GeoSearchBoundsTest {

    @Test
    void fromCreatesFiniteBoundsAroundCenterPoint() {
        GeoSearchBounds bounds = GeoSearchBounds.from(37.5665d, 126.9780d, 5.0d);

        assertThat(bounds.getMinLatitude()).isLessThan(37.5665d);
        assertThat(bounds.getMaxLatitude()).isGreaterThan(37.5665d);
        assertThat(bounds.getMinLongitude()).isLessThan(126.9780d);
        assertThat(bounds.getMaxLongitude()).isGreaterThan(126.9780d);
        assertThat(bounds.getMinLongitude()).isGreaterThan(-180.0d);
        assertThat(bounds.getMaxLongitude()).isLessThan(180.0d);
    }

    @Test
    void fromUsesFullLongitudeRangeAtPoleLatitude() {
        GeoSearchBounds bounds = GeoSearchBounds.from(90.0d, 127.0d, 30.0d);

        assertThat(bounds.getMinLatitude()).isGreaterThanOrEqualTo(-90.0d);
        assertThat(bounds.getMaxLatitude()).isEqualTo(90.0d);
        assertThat(bounds.getMinLongitude()).isEqualTo(-180.0d);
        assertThat(bounds.getMaxLongitude()).isEqualTo(180.0d);
    }

    @Test
    void fromKeepsZeroRadiusAtCenterPoint() {
        GeoSearchBounds bounds = GeoSearchBounds.from(37.0d, 127.0d, 0.0d);

        assertThat(bounds.getMinLatitude()).isEqualTo(37.0d);
        assertThat(bounds.getMaxLatitude()).isEqualTo(37.0d);
        assertThat(bounds.getMinLongitude()).isEqualTo(127.0d);
        assertThat(bounds.getMaxLongitude()).isEqualTo(127.0d);
    }

    @Test
    void candidateWindowExpandsResponseLimitButKeepsHardUpperBound() {
        assertThat(GeoSearchCandidateWindow.responseLimit(0)).isEqualTo(50);
        assertThat(GeoSearchCandidateWindow.responseLimit(500)).isEqualTo(200);

        assertThat(GeoSearchCandidateWindow.candidateLimit(1)).isEqualTo(200);
        assertThat(GeoSearchCandidateWindow.candidateLimit(50)).isEqualTo(250);
        assertThat(GeoSearchCandidateWindow.candidateLimit(200)).isEqualTo(1000);
        assertThat(GeoSearchCandidateWindow.candidateLimit(500)).isEqualTo(1000);
    }
}
