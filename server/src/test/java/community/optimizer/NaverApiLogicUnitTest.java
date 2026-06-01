package community.optimizer;

import community.facility.optimizer.client.NaverMapClient;
import community.facility.optimizer.dto.LocationDto;
import community.facility.optimizer.dto.OptimizationResponseDto;
import community.facility.optimizer.service.OptimizationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Naver API Logic Unit Test (No DB Dependency)
 */
@EnabledIfEnvironmentVariable(named = "RUN_REAL_API_TESTS", matches = "true")
@EnabledIfEnvironmentVariable(named = "NAVER_MAP_CLIENT_ID", matches = ".+")
@EnabledIfEnvironmentVariable(named = "NAVER_MAP_CLIENT_SECRET", matches = ".+")
public class NaverApiLogicUnitTest {

    private static final String CLIENT_ID_ENV = "NAVER_MAP_CLIENT_ID";
    private static final String CLIENT_SECRET_ENV = "NAVER_MAP_CLIENT_SECRET";

    private NaverMapClient naverMapClient;
    private OptimizationService optimizationService;

    @BeforeEach
    void setUp() {
        String clientId = requireEnv(CLIENT_ID_ENV);
        String clientSecret = requireEnv(CLIENT_SECRET_ENV);
        naverMapClient = new NaverMapClient();
        ReflectionTestUtils.setField(naverMapClient, "clientId", clientId);
        ReflectionTestUtils.setField(naverMapClient, "clientSecret", clientSecret);
        optimizationService = new OptimizationService(naverMapClient);
    }

    @Test
    @DisplayName("Verify Real Naver API Communication and Optimization")
    void testRealApiLogic() {
        List<String> addresses = Arrays.asList(
                "서울특별시 강남구 역삼동 858", 
                "서울특별시 마포구 양화로 160"
        );

        System.out.println("\n[Step 1] Testing Geocoding API...");
        for (String addr : addresses) {
            LocationDto loc = naverMapClient.getCoordinates(addr);
            assertNotNull(loc, addr + " failed to convert coordinates");
            System.out.println(String.format("-> %s: (Lat: %.5f, Lon: %.5f)", addr, loc.getLatitude(), loc.getLongitude()));
        }

        System.out.println("\n[Step 2] Running Optimization Engine...");
        OptimizationResponseDto response = optimizationService.optimize(addresses);

        System.out.println("\n========== Optimization Report ==========");
        System.out.println("Recommended Spot: " + response.getCandidates().get(0).getName());
        System.out.println("Actual Address: " + response.getCandidates().get(0).getAddress());
        System.out.println("Avg Travel Time: " + String.format("%.1f", response.getAvgTravelTime()) + " mins");
        System.out.println("Fairness Index(StdDev): " + String.format("%.2f", response.getTravelTimeStdDev()));
        System.out.println("Reason: " + response.getRecommendedReason());
        System.out.println("----------------------------------------");
        
        response.getUserResults().forEach(info -> {
            System.out.println(String.format("[%s] Time: %d mins (%s)", 
                info.getName(), info.getTravelTime(), info.getSummary()));
        });
        System.out.println("========================================\n");

        assertNotNull(response.getCandidates().get(0).getAddress());
        assertTrue(response.getAvgTravelTime() > 0);
    }

    private String requireEnv(String name) {
        String value = System.getenv(name);
        assertNotNull(value, name + " must be set when RUN_REAL_API_TESTS=true");
        assertFalse(value.isBlank(), name + " must not be blank when RUN_REAL_API_TESTS=true");
        return value;
    }
}
