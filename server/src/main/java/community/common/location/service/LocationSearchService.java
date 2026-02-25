package community.common.location.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.common.location.dto.LocationSearchDto;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class LocationSearchService {

    private static final String NAVER_GEOCODE_URL = "https://maps.apigw.ntruss.com/map-geocode/v2/geocode";
    private static final String NAVER_LOCAL_SEARCH_URL = "https://naveropenapi.apigw.ntruss.com/map-place/v1/search";

    @Value("${naver.client.id}")
    private String clientId;

    @Value("${naver.client.secret}")
    private String clientSecret;

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = new RestTemplate();

    public LocationSearchDto.SuggestResponse suggest(String query, int limit) {
        if (!StringUtils.hasText(query)) {
            return LocationSearchDto.SuggestResponse.builder()
                    .totalCount(0)
                    .items(List.of())
                    .build();
        }
        List<LocationSearchDto.SuggestItem> items = geocodeQuery(query, limit).stream()
                .map(this::toSuggestItem)
                .collect(Collectors.toList());

        return LocationSearchDto.SuggestResponse.builder()
                .totalCount(items.size())
                .items(items)
                .build();
    }

    public LocationSearchDto.GeocodeResponse geocode(String address) {
        if (!StringUtils.hasText(address)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try {
            AddressNode resolved = resolveAddressNodeWithFallback(address.trim());
            if (resolved == null) {
                throw new BusinessLogicException(ExceptionCode.ADDRESS_NOT_FOUND);
            }

            return LocationSearchDto.GeocodeResponse.builder()
                    .address(resolveAddress(resolved))
                    .roadAddress(emptyToNull(resolved.roadAddress))
                    .jibunAddress(emptyToNull(resolved.jibunAddress))
                    .latitude(resolved.latitude)
                    .longitude(resolved.longitude)
                    .build();
        } catch (ExternalApiException e) {
            log.error("Geocode upstream error. address={}", address, e);
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR);
        }
    }

    public LocationSearchDto.NearbyResponse nearby(double latitude, double longitude, double radiusKm, String keyword, int limit) {
        String query = StringUtils.hasText(keyword) ? keyword.trim() : "??㉱??⑹탳?";
        int fetchSize = Math.max(limit * 3, limit);
        List<LocationSearchDto.NearbyItem> candidates = searchNearbyFromNaver(latitude, longitude, query, radiusKm, fetchSize);

        List<LocationSearchDto.NearbyItem> filtered = candidates.stream()
                .filter(item -> item.getDistanceKm() != null && item.getDistanceKm() <= radiusKm)
                .sorted(Comparator.comparing(LocationSearchDto.NearbyItem::getDistanceKm, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(limit)
                .collect(Collectors.toList());

        return LocationSearchDto.NearbyResponse.builder()
                .totalCount(filtered.size())
                .items(filtered)
                .build();
    }

    private List<AddressNode> geocodeQuery(String query, int limit) {
        try {
            return geocodeQueryStrict(query, limit);
        } catch (ExternalApiException e) {
            log.error("Address geocode call failed. query={}", query, e);
            return List.of();
        }
    }

    private List<AddressNode> geocodeQueryStrict(String query, int limit) {
        URI uri = UriComponentsBuilder.fromHttpUrl(NAVER_GEOCODE_URL)
                .queryParam("query", query)
                .queryParam("count", Math.max(1, Math.min(limit, 20)))
                .build()
                .encode()
                .toUri();

        try {
            ResponseEntity<String> response = restTemplate.exchange(uri, HttpMethod.GET, new HttpEntity<>(buildHeaders()), String.class);
            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode addresses = root.path("addresses");
            if (addresses.isMissingNode() || addresses.isEmpty()) {
                return List.of();
            }
            List<AddressNode> rows = new ArrayList<>();
            for (JsonNode node : addresses) {
                Double lat = parseDouble(node.path("y").asText());
                Double lng = parseDouble(node.path("x").asText());
                if (lat == null || lng == null) continue;

                rows.add(new AddressNode(
                        node.path("roadAddress").asText(""),
                        node.path("jibunAddress").asText(""),
                        lat,
                        lng
                ));
            }
            return rows;
        } catch (Exception e) {
            throw new ExternalApiException("Geocode upstream call failed", e);
        }
    }

    private AddressNode resolveAddressNodeWithFallback(String query) {
        List<AddressNode> direct = geocodeQueryStrict(query, 1);
        if (!direct.isEmpty()) {
            return direct.get(0);
        }

        // ???嶺???곗뒧???類ㅺ뎄????濡?데 ???깅쐳??fallback (?? ??븐슙????逾?-> ??븐슙??
        // Normalize apartment/brand suffixes before external place fallback.
        for (String candidate : buildGeocodeCandidates(query)) {
            List<AddressNode> relaxedRows = geocodeQueryStrict(candidate, 1);
            if (!relaxedRows.isEmpty()) {
                return relaxedRows.get(0);
            }
        }

        String fallbackAddress = searchTopAddressByPlaceKeyword(query);
        if (!StringUtils.hasText(fallbackAddress)) {
            return null;
        }

        List<AddressNode> fallbackRows = geocodeQueryStrict(fallbackAddress, 1);
        if (fallbackRows.isEmpty()) {
            return null;
        }
        return fallbackRows.get(0);
    }

    private List<LocationSearchDto.NearbyItem> searchNearbyFromNaver(double latitude, double longitude, String query, double radiusKm, int display) {
        URI uri = UriComponentsBuilder.fromHttpUrl(NAVER_LOCAL_SEARCH_URL)
                .queryParam("query", query)
                .queryParam("coordinate", longitude + "," + latitude)
                .queryParam("radius", Math.max(1, (int) Math.round(radiusKm * 1000)))
                .queryParam("display", Math.max(1, Math.min(display, 50)))
                .build()
                .encode()
                .toUri();

        try {
            ResponseEntity<String> response = restTemplate.exchange(uri, HttpMethod.GET, new HttpEntity<>(buildHeaders()), String.class);
            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode items = root.path("items");
            if (items.isMissingNode() || items.isEmpty()) {
                return List.of();
            }

            List<LocationSearchDto.NearbyItem> rows = new ArrayList<>();
            for (JsonNode item : items) {
                String name = stripHtml(item.path("title").asText(""));
                String address = item.path("address").asText("");
                String roadAddress = item.path("roadAddress").asText("");
                String category = item.path("category").asText("");

                // Place search may return non-WGS84 coords; geocode by address for stable lat/lng in map rendering.
                // Local search API ??レ뒭筌뤿떥??嶺뚢뼰維?醫귣ご????몃┃???熬곥굥??address ?リ옇????怨쀬Ŧ ??????노쭨??
                LocationSearchDto.GeocodeResponse geocoded = geocodeSafe(StringUtils.hasText(roadAddress) ? roadAddress : address);
                if (geocoded == null || geocoded.getLatitude() == null || geocoded.getLongitude() == null) continue;

                double distance = calculateDistanceKm(latitude, longitude, geocoded.getLatitude(), geocoded.getLongitude());
                rows.add(LocationSearchDto.NearbyItem.builder()
                        .name(name)
                        .category(emptyToNull(category))
                        .address(emptyToNull(address))
                        .roadAddress(emptyToNull(roadAddress))
                        .latitude(geocoded.getLatitude())
                        .longitude(geocoded.getLongitude())
                        .distanceKm(round3(distance))
                        .build());
            }
            return rows;
        } catch (Exception e) {
            log.error("Nearby place search failed. lat={}, lng={}, query={}", latitude, longitude, query, e);
            return List.of();
        }
    }

    private String searchTopAddressByPlaceKeyword(String query) {
        URI uri = UriComponentsBuilder.fromHttpUrl(NAVER_LOCAL_SEARCH_URL)
                .queryParam("query", query)
                .queryParam("display", 5)
                .build()
                .encode()
                .toUri();

        try {
            ResponseEntity<String> response = restTemplate.exchange(uri, HttpMethod.GET, new HttpEntity<>(buildHeaders()), String.class);
            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode items = root.path("items");
            if (items.isMissingNode() || items.isEmpty()) {
                return null;
            }

            JsonNode first = items.get(0);
            String roadAddress = first.path("roadAddress").asText("");
            if (StringUtils.hasText(roadAddress)) {
                return roadAddress;
            }
            String address = first.path("address").asText("");
            return StringUtils.hasText(address) ? address : null;
        } catch (HttpClientErrorException.Unauthorized e) {
            // map-place API 亦껋꼶???????삵렱?? 401 ?꾩룇裕뉑틦? ???롪퍔???place fallback?? skip.
            // Skip place fallback when API subscription is unavailable.
            log.warn("Place-search API unauthorized. fallback skipped. query={}", query);
            return null;
        } catch (Exception e) {
            throw new ExternalApiException("Place-search upstream call failed", e);
        }
    }

    private List<String> buildGeocodeCandidates(String query) {
        String trimmed = query == null ? "" : query.trim();
        if (!StringUtils.hasText(trimmed)) return List.of();

        Set<String> candidates = new LinkedHashSet<>();
        candidates.add(trimmed);

        String normalized = trimmed.replaceAll("\\s+", " ").trim();
        if (StringUtils.hasText(normalized) && !trimmed.equals(normalized)) {
            candidates.add(normalized);
        }

        // Convert basement/surface floor suffix to building number candidate.
        String basementToNumber = normalized
                .replaceAll("\\s*[\\uC9C0\\uC0C1\\uC9C0\\uD558]{2}\\s*(\\d+)\\s*$", " $1")
                .replaceAll("\\s+", " ")
                .trim();
        if (StringUtils.hasText(basementToNumber) && !candidates.contains(basementToNumber)) {
            candidates.add(basementToNumber);
        }

        // Remove tail unit expressions (층/호/동) as fallback.
        String noUnitTail = basementToNumber
                .replaceAll("\\s*\\d+\\s*[\\uCE35\\uD638\\uB3D9]\\s*$", "")
                .trim();
        if (StringUtils.hasText(noUnitTail) && !candidates.contains(noUnitTail)) {
            candidates.add(noUnitTail);
        }

        // Keep road + lot number, trim trailing noisy tokens.
        String roadOnly = basementToNumber.replaceAll("(\\d+(-\\d+)?)\\s+.*$", "$1").trim();
        if (StringUtils.hasText(roadOnly) && !candidates.contains(roadOnly)) {
            candidates.add(roadOnly);
        }

        String compact = normalized.replace(" ", "");
        if (StringUtils.hasText(compact) && !candidates.contains(compact)) {
            candidates.add(compact);
        }

        return new ArrayList<>(candidates);
    }

    private LocationSearchDto.GeocodeResponse geocodeSafe(String address) {
        if (!StringUtils.hasText(address)) return null;
        List<AddressNode> rows = geocodeQuery(address, 1);
        if (rows.isEmpty()) return null;

        AddressNode row = rows.get(0);
        return LocationSearchDto.GeocodeResponse.builder()
                .address(resolveAddress(row))
                .roadAddress(emptyToNull(row.roadAddress))
                .jibunAddress(emptyToNull(row.jibunAddress))
                .latitude(row.latitude)
                .longitude(row.longitude)
                .build();
    }

    private HttpHeaders buildHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-NCP-APIGW-API-KEY-ID", clientId);
        headers.set("X-NCP-APIGW-API-KEY", clientSecret);
        return headers;
    }

    private LocationSearchDto.SuggestItem toSuggestItem(AddressNode node) {
        return LocationSearchDto.SuggestItem.builder()
                .address(resolveAddress(node))
                .roadAddress(emptyToNull(node.roadAddress))
                .jibunAddress(emptyToNull(node.jibunAddress))
                .latitude(node.latitude)
                .longitude(node.longitude)
                .build();
    }

    private String resolveAddress(AddressNode node) {
        if (StringUtils.hasText(node.roadAddress)) return node.roadAddress;
        return emptyToNull(node.jibunAddress);
    }

    private String stripHtml(String input) {
        if (!StringUtils.hasText(input)) return null;
        return input.replaceAll("<[^>]*>", "").trim();
    }

    private String emptyToNull(String value) {
        if (!StringUtils.hasText(value)) return null;
        return value.trim();
    }

    private Double parseDouble(String value) {
        if (!StringUtils.hasText(value)) return null;
        try {
            return Double.parseDouble(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private double calculateDistanceKm(double lat1, double lng1, double lat2, double lng2) {
        double earthRadiusKm = 6371.0d;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return earthRadiusKm * c;
    }

    private double round3(double value) {
        return Math.round(value * 1000d) / 1000d;
    }

    private static class AddressNode {
        private final String roadAddress;
        private final String jibunAddress;
        private final Double latitude;
        private final Double longitude;

        private AddressNode(String roadAddress, String jibunAddress, Double latitude, Double longitude) {
            this.roadAddress = roadAddress;
            this.jibunAddress = jibunAddress;
            this.latitude = latitude;
            this.longitude = longitude;
        }
    }

    private static class ExternalApiException extends RuntimeException {
        private ExternalApiException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
