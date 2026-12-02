package community.optimizer;

import community.facility.optimizer.dto.OptimizationResponseDto;
import community.facility.optimizer.service.OptimizationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Real external API integration test.
 * This test only runs when RUN_REAL_API_TESTS=true is set.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "RUN_REAL_API_TESTS", matches = "true")
@EnabledIfEnvironmentVariable(named = "NAVER_MAP_CLIENT_ID", matches = ".+")
@EnabledIfEnvironmentVariable(named = "NAVER_MAP_CLIENT_SECRET", matches = ".+")
public class OptimizationRealApiTest {

    @Autowired
    private OptimizationService optimizationService;

    @Test
    @DisplayName("Real optimization test between Gangnam and Hongdae")
    void realOptimizationTest() {
        List<String> addresses = Arrays.asList(
                "서울특별시 강남구 테헤란로 521",
                "서울특별시 마포구 양화로 160"
        );

        OptimizationResponseDto response = optimizationService.optimize(addresses);

        assertNotNull(response);
        assertFalse(response.getCandidates().isEmpty());
    }
}
