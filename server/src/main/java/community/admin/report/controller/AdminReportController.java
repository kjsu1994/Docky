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
import javax.validation.constraints.Positive;

@RestController
@RequestMapping("/admin/reports")
@RequiredArgsConstructor
@Validated
public class AdminReportController {

    private final ReportService reportService;

    @GetMapping
    public ResponseEntity<?> getReports(@RequestParam(defaultValue = "ALL") String status,
                                        @RequestParam(defaultValue = "1") @Min(1) int page,
                                        @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        ReportDto.PageResponse response = reportService.getAdminReports(status, page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/{report-id}")
    public ResponseEntity<?> getReport(@PathVariable("report-id") @Positive long reportId) {
        ReportDto.Response response = reportService.getAdminReportDetail(reportId);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PatchMapping("/{report-id}")
    public ResponseEntity<?> updateReport(@PathVariable("report-id") @Positive long reportId,
                                          @Valid @RequestBody ReportDto.AdminUpdateRequest request) {
        ReportDto.Response response = reportService.updateAdminReport(reportId, request);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
