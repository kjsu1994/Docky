package community.stats.controller;

import community.common.dto.SingleResponseDto;
import community.stats.dto.StatsDto;
import community.stats.service.AnomalyDetectionService;
import community.stats.service.StatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/stats")
@RequiredArgsConstructor
@Validated
public class StatsController {

    private final StatsService statsService;
    private final AnomalyDetectionService anomalyDetectionService;

    @GetMapping("/summary")
    public ResponseEntity<?> getSummary() {
        // Returns dashboard summary metrics
        StatsDto.SummaryResponse response = statsService.getSummary();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/visitors/compare")
    public ResponseEntity<?> getVisitorCompare() {
        // Returns today's and yesterday's visitor comparison
        StatsDto.VisitorCompareResponse response = statsService.getVisitorCompare();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/dashboard")
    public ResponseEntity<?> getDashboard() {
        // 홈/통계 첫 화면 요청 수를 줄이기 위해 summary와 visitor compare를 함께 반환한다.
        StatsDto.DashboardResponse response = statsService.getDashboard();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/trend")
    public ResponseEntity<?> getTrend(@RequestParam(defaultValue = "7") @Min(1) @Max(365) int days) {
        // Returns period trend for charting (boards/comments/visitors)
        StatsDto.TrendResponse response = statsService.getTrend(days);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/anomalies")
    public ResponseEntity<?> getAnomalies(@RequestParam(defaultValue = "20") @Min(1) @Max(200) int limit) {
        List<StatsDto.AnomalyEventResponse> response = anomalyDetectionService.getRecentEvents(limit).stream()
                .map(event -> new StatsDto.AnomalyEventResponse(
                        event.getMetric(),
                        event.getActorId(),
                        event.getCount(),
                        event.getZScore(),
                        event.getLimit(),
                        event.isLimitExceeded(),
                        event.isZScoreExceeded(),
                        event.getDetectedAt()
                ))
                .collect(Collectors.toList());
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
