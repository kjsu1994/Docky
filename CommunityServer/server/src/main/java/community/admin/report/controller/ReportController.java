package community.admin.report.controller;

import community.common.dto.SingleResponseDto;
import community.admin.report.dto.ReportDto;
import community.admin.report.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;

@RestController
@RequiredArgsConstructor
@Validated
public class ReportController {

    private final ReportService reportService;

    @PostMapping("/reports")
    public ResponseEntity<?> createReport(@Valid @RequestBody ReportDto.CreateRequest request) {
        ReportDto.Response response = reportService.createReport(request);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.CREATED);
    }

    @GetMapping("/reports/my")
    public ResponseEntity<?> getMyReports(@RequestParam(defaultValue = "ALL") String status,
                                          @RequestParam(defaultValue = "1") @Min(1) int page,
                                          @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        ReportDto.PageResponse response = reportService.getMyReports(status, page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
