package community.common.location.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.common.http.ExternalApiResponseReader;
import community.common.http.ExternalApiRestTemplateFactory;
import community.common.location.dto.LocationSearchDto;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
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
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class LocationSearchService {

    private static final String NAVER_GEOCODE_URL = "https://maps.apigw.ntruss.com/map-geocode/v2/geocode";
    private static final String NAVER_LOCAL_SEARCH_URL = "https://naveropenapi.apigw.ntruss.com/map-place/v1/search";
    private static final String NAVER_OPENAPI_LOCAL_SEARCH_URL = "https://openapi.naver.com/v1/search/local.json";
    private static final int CONNECT_TIMEOUT_MS = 2_000;
    private static final int READ_TIMEOUT_MS = 5_000;
    private static final int NAVER_JSON_MAX_BYTES = 4 * 1024 * 1024;
    private static final long GEOCODE_CACHE_TTL_MILLIS = 10 * 60 * 1000L;
    private static final int GEOCODE_CACHE_MAX_SIZE = 1_000;
    private static final ExecutorService NEARBY_GEOCODE_EXECUTOR = Executors.newFixedThreadPool(6, runnable -> {
        Thread thread = new Thread(runnable, "location-nearby-geocode");
        thread.setDaemon(true);
        return thread;
    });
    private final Map<String, CachedGeocode> geocodeSafeCache = new ConcurrentHashMap<>();
    static final int MAX_ADDRESS_QUERY_LENGTH = 120;
    static final int MAX_PLACE_KEYWORD_LENGTH = 60;
    static final double DEFAULT_NEARBY_RADIUS_KM = 3.0d;
    static final double MIN_NEARBY_RADIUS_KM = 1.0d;
    static final double MAX_NEARBY_RADIUS_KM = 30.0d;
    static final int DEFAULT_NEARBY_LIMIT = 20;
    static final int MIN_NEARBY_LIMIT = 1;
    static final int MAX_NEARBY_LIMIT = 50;
    static final int MIN_NEARBY_FETCH_SIZE = 10;

    @Value("${naver.client.id}")
    private String clientId;

    @Value("${naver.client.secret}")
    private String clientSecret;

    @Value("${naver.openapi.client-id:}")
    private String openApiClientId;

    @Value("${naver.openapi.client-secret:}")
    private String openApiClientSecret;

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = ExternalApiRestTemplateFactory.create(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS);
    private final AtomicBoolean placeSearchUnauthorized = new AtomicBoolean(false);

    public LocationSearchDto.SuggestResponse suggest(String query, int limit) {
        if (!StringUtils.hasText(query)) {
            return LocationSearchDto.SuggestResponse.builder()
                    .totalCount(0)
                    .items(List.of())
                    .build();
        }

        String keyword = normalizeExternalQuery(query, "", MAX_ADDRESS_QUERY_LENGTH);
        int cappedLimit = Math.max(1, Math.min(limit, 20));
        Set<String> dedup = new LinkedHashSet<>();
        List<LocationSearchDto.SuggestItem> items = new ArrayList<>();

        // 1) Prefer geocode-native address candidates first (best precision for exact road/jibun input).
        List<AddressNode> geocodeRows = geocodeQuery(keyword, cappedLimit);
        for (AddressNode node : geocodeRows) {
            if (items.size() >= cappedLimit) break;
            String uniqueKey = normalizeSuggestKey(resolveAddress(node));
            if (dedup.add(uniqueKey)) {
                items.add(toSuggestItem(node));
            }
        }

        // 2) Fallback to place-search candidates for building/apartment/landmark keywords.
        if (items.size() < cappedLimit) {
            List<PlaceCandidate> placeCandidates = searchPlaceCandidates(keyword, Math.max(cappedLimit * 2, 10));
            if (placeCandidates.isEmpty()) {
                placeCandidates = searchPlaceCandidatesFromOpenApi(keyword, Math.max(cappedLimit * 2, 10));
            }

            List<PlaceCandidate> ranked = placeCandidates.stream()
                    .sorted((a, b) -> Integer.compare(scorePlaceCandidate(keyword, b), scorePlaceCandidate(keyword, a)))
                    .collect(Collectors.toList());

            for (PlaceCandidate place : ranked) {
                if (items.size() >= cappedLimit) break;
                String address = StringUtils.hasText(place.roadAddress) ? place.roadAddress : place.address;
                if (!StringUtils.hasText(address)) continue;

                String uniqueKey = normalizeSuggestKey(address);
                if (!dedup.add(uniqueKey)) continue;

                items.add(LocationSearchDto.SuggestItem.builder()
                        .address(address)
                        .roadAddress(emptyToNull(place.roadAddress))
                        .jibunAddress(emptyToNull(place.address))
                        .latitude(null)
                        .longitude(null)
                        .build());
            }
        }

        return LocationSearchDto.SuggestResponse.builder()
                .totalCount(items.size())
                .items(items)
                .build();
    }

    public LocationSearchDto.GeocodeResponse geocode(String address) {
        if (!StringUtils.hasText(address)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        String normalizedAddress = normalizeExternalQuery(address, "", MAX_ADDRESS_QUERY_LENGTH);
        if (!StringUtils.hasText(normalizedAddress)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        try {
            AddressNode resolved = resolveAddressNodeWithFallback(normalizedAddress);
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
            log.error("Geocode upstream error. addressLength={}", safeLength(normalizedAddress), e);
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR);
        }
    }

    public LocationSearchDto.NearbyResponse nearby(double latitude, double longitude, double radiusKm, String keyword, int limit) {
        String query = normalizeExternalQuery(keyword, "편의점", MAX_PLACE_KEYWORD_LENGTH);
        double cappedRadiusKm = normalizeNearbyRadiusKm(radiusKm);
        int cappedLimit = normalizeNearbyLimit(limit);
        int fetchSize = normalizeNearbyFetchSize(cappedLimit);
        List<LocationSearchDto.NearbyItem> candidates = searchNearbyFromNaver(
                latitude,
                longitude,
                query,
                cappedRadiusKm,
                fetchSize,
                cappedLimit
        );

        List<LocationSearchDto.NearbyItem> filtered = candidates.stream()
                .filter(item -> item.getDistanceKm() != null && item.getDistanceKm() <= cappedRadiusKm)
                .sorted(Comparator.comparing(LocationSearchDto.NearbyItem::getDistanceKm, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(cappedLimit)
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
            log.error("Address geocode call failed. queryLength={}", safeLength(query), e);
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
            JsonNode root = readNaverJson(uri, buildHeaders());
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

        // Normalize apartment/brand suffixes before external place fallback.
        String trimmedQuery = query == null ? "" : query.trim();
        for (String candidate : buildGeocodeCandidates(query)) {
            // 직전에 실패한 원문 query와 동일한 첫 후보는 중복 외부 호출하지 않고 건너뛴다.
            if (trimmedQuery.equals(candidate)) {
                continue;
            }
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

    private List<LocationSearchDto.NearbyItem> searchNearbyFromNaver(
            double latitude,
            double longitude,
            String query,
            double radiusKm,
            int display,
            int targetResultCount
    ) {
        URI uri = UriComponentsBuilder.fromHttpUrl(NAVER_LOCAL_SEARCH_URL)
                .queryParam("query", query)
                .queryParam("coordinate", longitude + "," + latitude)
                .queryParam("radius", Math.max(1, (int) Math.round(radiusKm * 1000)))
                .queryParam("display", Math.max(1, Math.min(display, 50)))
                .build()
                .encode()
                .toUri();

        try {
            JsonNode root = readNaverJson(uri, buildHeaders());
            JsonNode items = root.path("items");
            if (items.isMissingNode() || items.isEmpty()) {
                return List.of();
            }

            List<JsonNode> itemNodes = new ArrayList<>();
            items.forEach(itemNodes::add);

            // 최대 50건의 순차 지오코딩 대기를 줄이기 위해 제한 스레드풀(6스레드)로 병렬 지오코딩한다.
            List<CompletableFuture<LocationSearchDto.GeocodeResponse>> geocodeFutures = itemNodes.stream()
                    .map(item -> {
                        String address = item.path("address").asText("");
                        String roadAddress = item.path("roadAddress").asText("");
                        String targetAddress = StringUtils.hasText(roadAddress) ? roadAddress : address;
                        return CompletableFuture.supplyAsync(() -> geocodeSafe(targetAddress), NEARBY_GEOCODE_EXECUTOR);
                    })
                    .collect(Collectors.toList());

            List<LocationSearchDto.NearbyItem> rows = new ArrayList<>();
            for (int i = 0; i < itemNodes.size(); i++) {
                JsonNode item = itemNodes.get(i);
                String name = stripHtml(item.path("title").asText(""));
                String address = item.path("address").asText("");
                String roadAddress = item.path("roadAddress").asText("");
                String category = item.path("category").asText("");

                // Place search may return non-WGS84 coords; geocode by address for stable lat/lng in map rendering.
                LocationSearchDto.GeocodeResponse geocoded = geocodeFutures.get(i).join();
                if (geocoded == null || geocoded.getLatitude() == null || geocoded.getLongitude() == null) continue;

                double distance = calculateDistanceKm(latitude, longitude, geocoded.getLatitude(), geocoded.getLongitude());
                if (distance > radiusKm) {
                    continue;
                }
                rows.add(LocationSearchDto.NearbyItem.builder()
                        .name(name)
                        .category(emptyToNull(category))
                        .address(emptyToNull(address))
                        .roadAddress(emptyToNull(roadAddress))
                        .latitude(geocoded.getLatitude())
                        .longitude(geocoded.getLongitude())
                        .distanceKm(round3(distance))
                        .build());
                if (rows.size() >= targetResultCount) {
                    break;
                }
            }
            return rows;
        } catch (Exception e) {
            log.error("Nearby place search failed. queryLength={}, display={}", safeLength(query), display, e);
            return List.of();
        }
    }

    private String searchTopAddressByPlaceKeyword(String query) {
        // place-search 401 이후 반복 호출을 중단해서 대량 import 지연을 줄인다.
        // Stop repeated place-search calls after first 401 to reduce batch import delay.
        if (placeSearchUnauthorized.get()) {
            return null;
        }

        URI uri = UriComponentsBuilder.fromHttpUrl(NAVER_LOCAL_SEARCH_URL)
                .queryParam("query", query)
                .queryParam("display", 5)
                .build()
                .encode()
                .toUri();

        try {
            JsonNode root = readNaverJson(uri, buildHeaders());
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
            // Skip place fallback when API subscription is unavailable.
            placeSearchUnauthorized.set(true);
            log.warn("Place-search API unauthorized. fallback skipped. queryLength={}", safeLength(query));
            return null;
        } catch (Exception e) {
            throw new ExternalApiException("Place-search upstream call failed", e);
        }
    }

    private List<PlaceCandidate> searchPlaceCandidates(String query, int display) {
        if (placeSearchUnauthorized.get()) {
            return List.of();
        }

        URI uri = UriComponentsBuilder.fromHttpUrl(NAVER_LOCAL_SEARCH_URL)
                .queryParam("query", query)
                .queryParam("display", Math.max(1, Math.min(display, 50)))
                .build()
                .encode()
                .toUri();

        try {
            JsonNode root = readNaverJson(uri, buildHeaders());
            JsonNode items = root.path("items");
            if (items.isMissingNode() || items.isEmpty()) {
                return List.of();
            }

            List<PlaceCandidate> rows = new ArrayList<>();
            for (JsonNode item : items) {
                rows.add(new PlaceCandidate(
                        stripHtml(item.path("title").asText("")),
                        item.path("roadAddress").asText(""),
                        item.path("address").asText("")
                ));
            }
            return rows;
        } catch (HttpClientErrorException.Unauthorized e) {
            placeSearchUnauthorized.set(true);
            log.warn("Place-search API unauthorized. suggest fallback skipped. queryLength={}", safeLength(query));
            return List.of();
        } catch (Exception e) {
            log.error("Place-search suggest fallback failed. queryLength={}", safeLength(query), e);
            return List.of();
        }
    }

    private List<PlaceCandidate> searchPlaceCandidatesFromOpenApi(String query, int display) {
        URI uri = UriComponentsBuilder.fromHttpUrl(NAVER_OPENAPI_LOCAL_SEARCH_URL)
                .queryParam("query", query)
                .queryParam("display", Math.max(1, Math.min(display, 10)))
                .queryParam("start", 1)
                .build()
                .encode()
                .toUri();

        try {
            JsonNode root = readNaverJson(uri, buildOpenApiHeaders());
            JsonNode items = root.path("items");
            if (items.isMissingNode() || items.isEmpty()) {
                return List.of();
            }

            List<PlaceCandidate> rows = new ArrayList<>();
            for (JsonNode item : items) {
                rows.add(new PlaceCandidate(
                        stripHtml(item.path("title").asText("")),
                        item.path("roadAddress").asText(""),
                        item.path("address").asText("")
                ));
            }
            return rows;
        } catch (HttpClientErrorException.Unauthorized e) {
            log.warn("OpenAPI local-search unauthorized. suggest fallback skipped. queryLength={}", safeLength(query));
            return List.of();
        } catch (Exception e) {
            log.error("OpenAPI local-search suggest fallback failed. queryLength={}", safeLength(query), e);
            return List.of();
        }
    }

    private int scorePlaceCandidate(String query, PlaceCandidate item) {
        String normalizedQuery = normalizeSuggestKey(query);
        String title = normalizeSuggestKey(item.title);
        String road = normalizeSuggestKey(item.roadAddress);
        String address = normalizeSuggestKey(item.address);

        int score = 0;
        score += scoreContains(normalizedQuery, title, 120, 90);
        score += scoreContains(normalizedQuery, road, 110, 80);
        score += scoreContains(normalizedQuery, address, 100, 70);

        String[] tokens = normalizedQuery.split(" ");
        for (String token : tokens) {
            if (!StringUtils.hasText(token) || token.length() < 2) continue;
            if (title.contains(token) || road.contains(token) || address.contains(token)) {
                score += 10;
            }
        }
        return score;
    }

    private int scoreContains(String keyword, String target, int startsWithScore, int containsScore) {
        if (!StringUtils.hasText(keyword) || !StringUtils.hasText(target)) return 0;
        if (target.startsWith(keyword)) return startsWithScore;
        if (target.contains(keyword)) return containsScore;
        return 0;
    }

    private String normalizeSuggestKey(String value) {
        if (!StringUtils.hasText(value)) return "";
        return value.trim().replaceAll("\\s+", " ").toLowerCase();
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
        String normalizedAddress = normalizeExternalQuery(address, "", MAX_ADDRESS_QUERY_LENGTH);
        if (!StringUtils.hasText(normalizedAddress)) return null;

        long now = System.currentTimeMillis();
        CachedGeocode cached = geocodeSafeCache.get(normalizedAddress);
        if (cached != null && cached.expiresAtMillis > now) {
            return cached.response;
        }

        List<AddressNode> rows = geocodeQuery(normalizedAddress, 1);
        LocationSearchDto.GeocodeResponse result = null;
        if (!rows.isEmpty()) {
            AddressNode row = rows.get(0);
            result = LocationSearchDto.GeocodeResponse.builder()
                    .address(resolveAddress(row))
                    .roadAddress(emptyToNull(row.roadAddress))
                    .jibunAddress(emptyToNull(row.jibunAddress))
                    .latitude(row.latitude)
                    .longitude(row.longitude)
                    .build();
        }
        if (geocodeSafeCache.size() >= GEOCODE_CACHE_MAX_SIZE) {
            geocodeSafeCache.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis <= now);
            if (geocodeSafeCache.size() >= GEOCODE_CACHE_MAX_SIZE) {
                geocodeSafeCache.clear();
            }
        }
        geocodeSafeCache.put(normalizedAddress, new CachedGeocode(result, now + GEOCODE_CACHE_TTL_MILLIS));
        return result;
    }

    private static class CachedGeocode {
        private final LocationSearchDto.GeocodeResponse response;
        private final long expiresAtMillis;

        private CachedGeocode(LocationSearchDto.GeocodeResponse response, long expiresAtMillis) {
            this.response = response;
            this.expiresAtMillis = expiresAtMillis;
        }
    }

    private HttpHeaders buildHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-NCP-APIGW-API-KEY-ID", clientId);
        headers.set("X-NCP-APIGW-API-KEY", clientSecret);
        return headers;
    }

    private JsonNode readNaverJson(URI uri, HttpHeaders headers) throws java.io.IOException {
        String body = ExternalApiResponseReader.getForUtf8(restTemplate, uri, headers, NAVER_JSON_MAX_BYTES);
        return objectMapper.readTree(body);
    }

    private HttpHeaders buildOpenApiHeaders() {
        HttpHeaders headers = new HttpHeaders();
        String resolvedClientId = StringUtils.hasText(openApiClientId) ? openApiClientId : clientId;
        String resolvedClientSecret = StringUtils.hasText(openApiClientSecret) ? openApiClientSecret : clientSecret;
        headers.set("X-Naver-Client-Id", resolvedClientId);
        headers.set("X-Naver-Client-Secret", resolvedClientSecret);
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

    static String normalizeExternalQuery(String value, String fallback, int maxLength) {
        String normalized = StringUtils.hasText(value) ? value.trim().replaceAll("\\s+", " ") : fallback;
        if (!StringUtils.hasText(normalized)) {
            return "";
        }
        return normalized.length() > maxLength ? normalized.substring(0, maxLength) : normalized;
    }

    static double normalizeNearbyRadiusKm(double radiusKm) {
        if (!Double.isFinite(radiusKm)) {
            return DEFAULT_NEARBY_RADIUS_KM;
        }
        return Math.max(MIN_NEARBY_RADIUS_KM, Math.min(MAX_NEARBY_RADIUS_KM, radiusKm));
    }

    static int normalizeNearbyLimit(int limit) {
        if (limit < MIN_NEARBY_LIMIT) {
            return DEFAULT_NEARBY_LIMIT;
        }
        return Math.max(MIN_NEARBY_LIMIT, Math.min(MAX_NEARBY_LIMIT, limit));
    }

    static int normalizeNearbyFetchSize(int limit) {
        int cappedLimit = normalizeNearbyLimit(limit);
        return Math.min(MAX_NEARBY_LIMIT, Math.max(MIN_NEARBY_FETCH_SIZE, cappedLimit * 2));
    }

    private static int safeLength(String value) {
        return value == null ? 0 : value.length();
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

    private static class PlaceCandidate {
        private final String title;
        private final String roadAddress;
        private final String address;

        private PlaceCandidate(String title, String roadAddress, String address) {
            this.title = title;
            this.roadAddress = roadAddress;
            this.address = address;
        }
    }

    private static class ExternalApiException extends RuntimeException {
        private ExternalApiException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}


