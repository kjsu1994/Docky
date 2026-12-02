package community.facility.optimizer.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.common.http.ExternalApiResponseReader;
import community.common.http.ExternalApiRestTemplateFactory;
import community.facility.optimizer.dto.LocationDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * NAVER Map API client.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NaverMapClient {
    private static final String GEOCODE_URL = "https://maps.apigw.ntruss.com/map-geocode/v2/geocode";
    private static final String REVERSE_GEOCODE_URL = "https://maps.apigw.ntruss.com/map-reversegeocode/v2/gc";
    private static final String DIRECTIONS_15_URL = "https://maps.apigw.ntruss.com/map-direction-15/v1/driving";
    private static final String DIRECTIONS_5_URL = "https://maps.apigw.ntruss.com/map-direction/v1/driving";
    private static final String PLACE_URL = "https://naveropenapi.apigw.ntruss.com/map-place/v1/search";
    private static final int CONNECT_TIMEOUT_MS = 2_000;
    private static final int READ_TIMEOUT_MS = 8_000;
    private static final int NAVER_JSON_MAX_BYTES = 4 * 1024 * 1024;
    private static final int PLACE_SEARCH_DISPLAY_LIMIT = 5;

    @Value("${naver.client.id}")
    private String clientId;

    @Value("${naver.client.secret}")
    private String clientSecret;

    @Value("${naver.directions.enable-15:false}")
    private boolean enableDirections15;

    private final RestTemplate restTemplate = ExternalApiRestTemplateFactory.create(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS);
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Address -> coordinates.
     */
    public LocationDto getCoordinates(String address) {
        for (String candidate : buildGeocodeCandidates(address)) {
            LocationDto resolved = getCoordinatesStrict(candidate, address);
            if (resolved != null) {
                return resolved;
            }
        }
        return null;
    }

    private LocationDto getCoordinatesStrict(String query, String originalAddress) {
        HttpHeaders headers = getHeaders();
        URI uri = UriComponentsBuilder.fromHttpUrl(GEOCODE_URL)
                .queryParam("query", query)
                .build().encode().toUri();

        try {
            JsonNode root = readNaverJson(uri, headers);
            JsonNode addresses = root.path("addresses");

            if (addresses.isMissingNode() || addresses.isEmpty()) {
                return null;
            }

            JsonNode addressNode = addresses.get(0);
            return LocationDto.builder()
                    .address(originalAddress)
                    .longitude(addressNode.path("x").asDouble())
                    .latitude(addressNode.path("y").asDouble())
                    .build();
        } catch (Exception e) {
            log.error("Geocoding API failed. queryLength={}, errorType={}", safeLength(query), e.getClass().getSimpleName(), e);
            return null;
        }
    }

    private List<String> buildGeocodeCandidates(String address) {
        if (address == null) {
            return List.of();
        }
        String trimmed = address.trim();
        if (trimmed.isBlank()) {
            return List.of();
        }

        List<String> candidates = new ArrayList<>();
        candidates.add(trimmed);

        String normalized = trimmed.replaceAll("\\s+", " ").trim();
        if (!normalized.isBlank() && !candidates.contains(normalized)) {
            candidates.add(normalized);
        }

        String basementToNumber = normalized
                .replaceAll("\\s*[\\uC9C0\\uC0C1\\uC9C0\\uD558]{2}\\s*(\\d+)\\s*$", " $1")
                .replaceAll("\\s+", " ")
                .trim();
        if (!basementToNumber.isBlank() && !candidates.contains(basementToNumber)) {
            candidates.add(basementToNumber);
        }

        String noUnitTail = basementToNumber
                .replaceAll("\\s*\\d+\\s*[\\uCE35\\uD638\\uB3D9]\\s*$", "")
                .trim();
        if (!noUnitTail.isBlank() && !candidates.contains(noUnitTail)) {
            candidates.add(noUnitTail);
        }

        String roadOnly = basementToNumber.replaceAll("(\\d+(-\\d+)?)\\s+.*$", "$1").trim();
        if (!roadOnly.isBlank() && !candidates.contains(roadOnly)) {
            candidates.add(roadOnly);
        }

        return candidates;
    }

    /**
     * Driving ETA in minutes.
     * Default is Directions5 for cost efficiency.
     * Directions15 can be enabled only for advanced use-cases by config.
     */
    public Integer getTravelTimeMinutes(Double startLat, Double startLon, Double endLat, Double endLon) {
        Integer from5 = requestTravelTimeMinutes(DIRECTIONS_5_URL, startLat, startLon, endLat, endLon);
        if (from5 != null) {
            return from5;
        }

        if (enableDirections15) {
            return requestTravelTimeMinutes(DIRECTIONS_15_URL, startLat, startLon, endLat, endLon);
        }

        return null;
    }

    private Integer requestTravelTimeMinutes(
            String baseUrl,
            Double startLat,
            Double startLon,
            Double endLat,
            Double endLon
    ) {
        HttpHeaders headers = getHeaders();
        String start = startLon + "," + startLat;
        String goal = endLon + "," + endLat;

        URI uri = UriComponentsBuilder.fromHttpUrl(baseUrl)
                .queryParam("start", start)
                .queryParam("goal", goal)
                .queryParam("option", "traoptimal")
                .build().encode().toUri();

        try {
            String body = readNaverBody(uri, headers);
            if (body == null || body.isEmpty()) {
                log.info("Directions response body is empty. provider={}", directionsProvider(baseUrl));
                return null;
            }

            JsonNode root = objectMapper.readTree(body);
            JsonNode route = root.path("code").asInt() != 0 ? null : root.path("route").path("traoptimal");

            if (route == null || route.isMissingNode() || route.isEmpty()) {
                log.info("Directions route not found. code={}, provider={}", root.path("code").asText(), directionsProvider(baseUrl));
                return null;
            }

            long durationMs = route.get(0).path("summary").path("duration").asLong(0);
            return (int) (durationMs / 1000 / 60);
        } catch (Exception e) {
            log.info("Directions API call failed. provider={}, errorType={}", directionsProvider(baseUrl), e.getClass().getSimpleName());
            return null;
        }
    }

    private String directionsProvider(String baseUrl) {
        return DIRECTIONS_15_URL.equals(baseUrl) ? "NAVER_DIRECTIONS_15" : "NAVER_DIRECTIONS_5";
    }

    /**
     * Coordinates -> address text.
     */
    public String reverseGeocode(Double lat, Double lon) {
        HttpHeaders headers = getHeaders();
        URI uri = UriComponentsBuilder.fromHttpUrl(REVERSE_GEOCODE_URL)
                .queryParam("coords", lon + "," + lat)
                .queryParam("output", "json")
                .queryParam("orders", "addr,roadaddr")
                .build().encode().toUri();

        try {
            JsonNode root = readNaverJson(uri, headers);
            JsonNode results = root.path("results");

            if (results.isMissingNode() || results.isEmpty()) {
                return "주소를 찾지 못했습니다.";
            }

            // KR+EN: prefer roadaddr so UI shows detailed road + building number.
            JsonNode preferred = pickPreferredReverseResult(results);
            String detailed = buildDetailedAddress(preferred);
            if (!detailed.isBlank()) {
                return detailed;
            }
            return buildDetailedAddress(results.get(0));
        } catch (Exception e) {
            log.error("Reverse geocoding API failed. provider=NAVER_REVERSE_GEOCODE, errorType={}", e.getClass().getSimpleName(), e);
            return "주소 변환에 실패했습니다.";
        }
    }

    private JsonNode pickPreferredReverseResult(JsonNode results) {
        for (JsonNode result : results) {
            String name = result.path("name").asText("");
            if ("roadaddr".equalsIgnoreCase(name)) {
                return result;
            }
        }
        return results.get(0);
    }

    private String buildDetailedAddress(JsonNode result) {
        if (result == null || result.isMissingNode()) {
            return "";
        }

        JsonNode region = result.path("region");
        String area1 = region.path("area1").path("name").asText("");
        String area2 = region.path("area2").path("name").asText("");
        String area3 = region.path("area3").path("name").asText("");
        String area4 = region.path("area4").path("name").asText("");

        JsonNode land = result.path("land");
        String roadName = land.path("name").asText("");
        String number1 = land.path("number1").asText("");
        String number2 = land.path("number2").asText("");
        String lotNum = number2 == null || number2.isBlank() ? number1 : number1 + "-" + number2;

        String regionPart = String.join(" ", List.of(area1, area2, area3, area4).stream()
                .filter(v -> v != null && !v.isBlank())
                .toList());
        String landPart = String.join(" ", List.of(roadName, lotNum).stream()
                .filter(v -> v != null && !v.isBlank())
                .toList());

        String merged = String.join(" ", List.of(regionPart, landPart).stream()
                .filter(v -> v != null && !v.isBlank())
                .toList());
        return merged.trim();
    }

    /**
     * Search nearby hubs around coordinate by keyword.
     */
    public List<LocationDto> searchNearbyHubs(Double lat, Double lon, String keyword) {
        return searchNearbyHubs(lat, lon, keyword, PLACE_SEARCH_DISPLAY_LIMIT);
    }

    public List<LocationDto> searchNearbyHubs(Double lat, Double lon, String keyword, int limit) {
        int safeLimit = Math.min(Math.max(1, limit), PLACE_SEARCH_DISPLAY_LIMIT);
        HttpHeaders headers = getHeaders();

        URI uri = UriComponentsBuilder.fromHttpUrl(PLACE_URL)
                .queryParam("query", keyword)
                .queryParam("coordinate", lon + "," + lat)
                .queryParam("display", safeLimit)
                .build().encode().toUri();

        try {
            JsonNode root = readNaverJson(uri, headers);
            JsonNode items = root.path("items");

            List<LocationDto> hubs = new ArrayList<>();
            for (JsonNode item : items) {
                // KATECH-like coordinates may appear in place API, re-geocode by address for WGS84 safety.
                String title = item.path("title").asText().replaceAll("<[^>]*>", "");
                String address = item.path("address").asText();

                LocationDto preciseLoc = getCoordinates(address);
                if (preciseLoc != null) {
                    preciseLoc.setName(title);
                    preciseLoc.setAddress(address);
                    hubs.add(preciseLoc);
                }
                if (hubs.size() >= safeLimit) {
                    break;
                }
            }
            return hubs;
        } catch (Exception e) {
            log.error("Local search API failed. keywordLength={}, errorType={}", safeLength(keyword), e.getClass().getSimpleName(), e);
            return Collections.emptyList();
        }
    }

    private int safeLength(String value) {
        return value == null ? 0 : value.length();
    }

    private JsonNode readNaverJson(URI uri, HttpHeaders headers) throws java.io.IOException {
        return objectMapper.readTree(readNaverBody(uri, headers));
    }

    private String readNaverBody(URI uri, HttpHeaders headers) {
        return ExternalApiResponseReader.getForUtf8(restTemplate, uri, headers, NAVER_JSON_MAX_BYTES);
    }

    private HttpHeaders getHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-NCP-APIGW-API-KEY-ID", clientId);
        headers.set("X-NCP-APIGW-API-KEY", clientSecret);
        return headers;
    }
}
