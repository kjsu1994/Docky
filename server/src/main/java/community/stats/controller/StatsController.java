package community.stats.controller;

import community.globaldto.SingleResponseDto;
import community.stats.dto.StatsDto;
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

@RestController
@RequestMapping("/stats")
@RequiredArgsConstructor
@Validated
public class StatsController {

    private final StatsService statsService;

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

    @GetMapping("/trend")
    public ResponseEntity<?> getTrend(@RequestParam(defaultValue = "7") @Min(1) @Max(365) int days) {
        // Returns period trend for charting (boards/comments/visitors)
        StatsDto.TrendResponse response = statsService.getTrend(days);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
