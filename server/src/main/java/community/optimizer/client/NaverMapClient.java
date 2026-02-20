package community.optimizer.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.optimizer.dto.LocationDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 네이버 지도 API 통신 클라이언트 (최종 안정화 버전)
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NaverMapClient {

    @Value("${naver.client.id}")
    private String clientId;

    @Value("${naver.client.secret}")
    private String clientSecret;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * 주소를 좌표로 변환 (Geocoding)
     */
    public LocationDto getCoordinates(String address) {
        String url = "https://maps.apigw.ntruss.com/map-geocode/v2/geocode";
        
        HttpHeaders headers = getHeaders();
        URI uri = UriComponentsBuilder.fromHttpUrl(url)
                .queryParam("query", address)
                .build().encode().toUri();

        try {
            ResponseEntity<String> response = restTemplate.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), String.class);
            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode addresses = root.path("addresses");
            
            if (addresses.isMissingNode() || addresses.isEmpty()) return null;
            
            JsonNode addressNode = addresses.get(0);
            return LocationDto.builder()
                    .address(address)
                    .longitude(addressNode.path("x").asDouble())
                    .latitude(addressNode.path("y").asDouble())
                    .build();
        } catch (Exception e) {
            log.error("Geocoding API Error: {}", e.getMessage());
            return null;
        }
    }

    /**
     * 이동 시간 조회 (Directions 5 - Driving) - Null Safe 파싱 적용
     */
    public Integer getTravelTimeMinutes(Double startLat, Double startLon, Double endLat, Double endLon) {
        String url = "https://maps.apigw.ntruss.com/map-direction/v1/driving";
        
        HttpHeaders headers = getHeaders();
        String start = startLon + "," + startLat;
        String goal = endLon + "," + endLat;

        URI uri = UriComponentsBuilder.fromHttpUrl(url)
                .queryParam("start", start)
                .queryParam("goal", goal)
                .queryParam("option", "traoptimal")
                .build().encode().toUri();

        try {
            ResponseEntity<String> response = restTemplate.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), String.class);
            String body = response.getBody();
            if (body == null || body.isEmpty()) {
                log.warn("Directions API 응답 바디가 비어있습니다.");
                return null;
            }

            JsonNode root = objectMapper.readTree(body);
            JsonNode route = root.path("code").asInt() != 0 ? null : root.path("route").path("traoptimal");
            
            if (route == null || route.isMissingNode() || route.isEmpty()) {
                log.warn("유효한 경로를 찾을 수 없습니다 (응답 코드: {})", root.path("code").asText());
                return null;
            }

            long durationMs = route.get(0).path("summary").path("duration").asLong(0);
            return (int) (durationMs / 1000 / 60);
        } catch (Exception e) {
            log.error("Directions API Error: {} - URI: {}", e.getMessage(), uri);
            return null;
        }
    }

    /**
     * 좌표를 주소로 변환 (Reverse Geocoding)
     */
    public String reverseGeocode(Double lat, Double lon) {
        String url = "https://maps.apigw.ntruss.com/map-reversegeocode/v2/gc";
        
        HttpHeaders headers = getHeaders();
        URI uri = UriComponentsBuilder.fromHttpUrl(url)
                .queryParam("coords", lon + "," + lat)
                .queryParam("output", "json")
                .queryParam("orders", "addr,roadaddr")
                .build().encode().toUri();

        try {
            ResponseEntity<String> response = restTemplate.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), String.class);
            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode results = root.path("results");
            
            if (results.isMissingNode() || results.isEmpty()) return "주소 정보 없음";

            JsonNode region = results.get(0).path("region");
            String area1 = region.path("area1").path("name").asText("");
            String area2 = region.path("area2").path("name").asText("");
            String area3 = region.path("area3").path("name").asText("");
            String area4 = region.path("area4").path("name").asText("");

            return String.format("%s %s %s %s", area1, area2, area3, area4).trim();
        } catch (Exception e) {
            log.error("Reverse Geocoding API Error: {}", e.getMessage());
            return "주소 변환 실패";
        }
    }

    /**
     * 특정 좌표 주변의 주요 거점(지하철역, 터미널 등) 검색
     */
    public List<LocationDto> searchNearbyHubs(Double lat, Double lon, String keyword) {
        String url = "https://naveropenapi.apigw.ntruss.com/map-place/v1/search";
        
        HttpHeaders headers = getHeaders();

        URI uri = UriComponentsBuilder.fromHttpUrl(url)
                .queryParam("query", keyword)
                .queryParam("coordinate", lon + "," + lat)
                .build().encode().toUri();

        try {
            ResponseEntity<String> response = restTemplate.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), String.class);
            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode items = root.path("items");
            
            List<LocationDto> hubs = new ArrayList<>();
            for (JsonNode item : items) {
                // 검색 결과는 KATECH 좌표계로 올 수 있으므로, 다시 Geocoding을 통해 위경도로 정밀하게 변환
                String title = item.path("title").asText().replaceAll("<[^>]*>", ""); // HTML 태그 제거
                String address = item.path("address").asText();
                
                // 검색된 주소로 다시 정밀 좌표 획득 (Re-Geocoding)
                LocationDto preciseLoc = getCoordinates(address);
                if (preciseLoc != null) {
                    preciseLoc.setName(title);
                    hubs.add(preciseLoc);
                }
            }
            return hubs;
        } catch (Exception e) {
            log.error("Local Search API Error: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private HttpHeaders getHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-NCP-APIGW-API-KEY-ID", clientId);
        headers.set("X-NCP-APIGW-API-KEY", clientSecret);
        return headers;
    }
}
