package community.facility.optimizer.dto;

import lombok.*;
import java.util.List;

/**
 * 고성능 최적화 결과 리포트 DTO
 * (최적 후보지 리스트와 시간 통계 포함)
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OptimizationResponseDto {
    private List<LocationDto> candidates;      // 추천 중간 지점 리포트 (상위 3개 등)
    private Double avgTravelTime;             // 평균 소요 시간 (분 단위)
    private Double travelTimeStdDev;          // 이동 시간 표준편차 (공정성 지수)
    private String recommendedReason;          // 추천 사유 (예: "모두가 30분 내외로 올 수 있는 가장 공정한 곳입니다.")
    private List<UserTravelInfo> userResults; // 각 사용자별 상세 이동 정보
    
    @Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
    public static class UserTravelInfo {
        private String name;           // 사용자 이름
        private Integer travelTime;    // 소요 시간 (분)
        private String summary;        // 경로 요약 (예: "지하철 2호선 이용")
    }
}
