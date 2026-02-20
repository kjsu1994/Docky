package community.optimizer;

import community.optimizer.dto.OptimizationResponseDto;
import community.optimizer.service.OptimizationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 네이버 지도 실제 API 연동 테스트
 * (사용자가 입력한 실제 키를 사용하여 통신 및 최적화 수행)
 */
@SpringBootTest
@ActiveProfiles("api-key") // 실제 키가 들어있는 프로파일 사용
public class OptimizationRealApiTest {

    @Autowired
    private OptimizationService optimizationService;

    @Test
    @DisplayName("강남과 홍대 사이의 최적 지점 산출 실전 테스트")
    void realOptimizationTest() {
        // 1. 테스트용 주소 설정 (강남역 vs 홍대입구역)
        List<String> addresses = Arrays.asList(
                "서울특별시 강남구 역삼동 858", // 강남역
                "서울특별시 마포구 양화로 160"  // 홍대입구역
        );

        // 2. 최적화 엔진 실행
        System.out.println("=== 최적화 연산 시작 ===");
        OptimizationResponseDto response = optimizationService.optimize(addresses);

        // 3. 결과 검증 및 출력
        assertNotNull(response);
        assertFalse(response.getCandidates().isEmpty());

        System.out.println("추천 장소: " + response.getCandidates().get(0).getName());
        System.out.println("실제 주소: " + response.getCandidates().get(0).getAddress());
        System.out.println("평균 이동 시간: " + response.getAvgTravelTime() + "분");
        System.out.println("공정성 지수(표준편차): " + response.getTravelTimeStdDev());
        System.out.println("추천 사유: " + response.getRecommendedReason());

        response.getUserResults().forEach(info -> {
            System.out.println(String.format("[%s] 소요시간: %d분 (%s)", 
                info.getName(), info.getTravelTime(), info.getSummary()));
        });
        
        System.out.println("=== 최적화 연산 완료 ===");
    }
}
