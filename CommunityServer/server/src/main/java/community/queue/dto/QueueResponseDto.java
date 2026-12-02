package community.queue.dto;

import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QueueResponseDto {
    private String userId;
    private Long rank;
    private Long totalWaiting;
    private Long expectedTime;
    private String status;

    private Long waitedSeconds;
    private String priority;
    private Long rejoinGraceSeconds;
    private Long pollIntervalSeconds;
}
