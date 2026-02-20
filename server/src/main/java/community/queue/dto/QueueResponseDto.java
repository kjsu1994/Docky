package community.queue.dto;

import lombok.*;

/**
 * 대기열 상태 응답 DTO
 * (내 앞의 대기자 수, 총 대기자 수, 예상 대기 시간 등을 포함)
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QueueResponseDto {
    private String userId;        // 사용자 식별자
    private Long rank;            // 현재 내 대기 순번 (0부터 시작)
    private Long totalWaiting;    // 현재 총 대기 인원
    private Long expectedTime;    // 예상 대기 시간 (초 단위)
    private String status;        // 상태 (WAITING, ALLOWED)
}
