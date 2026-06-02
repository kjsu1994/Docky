package community.common.location.service;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class NaverLocationResponseReaderContractTest {

    @Test
    void locationSearchServiceUsesBoundedReaderForExternalJson() throws IOException {
        String source = Files.readString(Path.of(
                "src/main/java/community/common/location/service/LocationSearchService.java"));

        assertThat(source)
                .contains("ExternalApiResponseReader.getForUtf8")
                .contains("NAVER_JSON_MAX_BYTES")
                .contains("normalizeNearbyFetchSize(cappedLimit)")
                .contains("rows.size() >= targetResultCount")
                .doesNotContain("ResponseEntity<String>")
                .doesNotContain("restTemplate.exchange");
    }

    @Test
    void naverMapClientUsesBoundedReaderForExternalJson() throws IOException {
        String source = Files.readString(Path.of(
                "src/main/java/community/facility/optimizer/client/NaverMapClient.java"));

        assertThat(source)
                .contains("ExternalApiResponseReader.getForUtf8")
                .contains("NAVER_JSON_MAX_BYTES")
                .contains("searchNearbyHubs(Double lat, Double lon, String keyword, int limit)")
                .contains("queryParam(\"display\", safeLimit)")
                .contains("hubs.size() >= safeLimit")
                .doesNotContain("ResponseEntity<String>")
                .doesNotContain("restTemplate.exchange");
    }
}
