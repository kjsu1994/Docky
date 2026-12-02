package community.stats.controller;

import community.common.dto.SingleResponseDto;
import community.realtime.RealtimeOperationsDto;
import community.realtime.RealtimeOperationsService;
import community.stats.admin.AdminAnomalyDto;
import community.stats.admin.AdminAnomalyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Positive;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

@RestController
@RequestMapping("/admin/anomalies")
@RequiredArgsConstructor
@Validated
public class AdminAnomalyController {

    private final AdminAnomalyService adminAnomalyService;
    private final RealtimeOperationsService realtimeOperationsService;

    @GetMapping("/incidents")
    public ResponseEntity<?> getIncidents(@RequestParam(defaultValue = "ALL") String status,
                                          @RequestParam(defaultValue = "1") @Min(1) int page,
                                          @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        AdminAnomalyDto.IncidentListResponse response = adminAnomalyService.getIncidents(status, page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/incidents/{incident-id}")
    public ResponseEntity<?> getIncidentDetail(@Positive @PathVariable("incident-id") long incidentId) {
        AdminAnomalyDto.IncidentDetailResponse response = adminAnomalyService.getIncidentDetail(incidentId);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PatchMapping("/incidents/{incident-id}")
    public ResponseEntity<?> updateIncident(@Positive @PathVariable("incident-id") long incidentId,
                                             @Valid @RequestBody AdminAnomalyDto.IncidentUpdateRequest request,
                                             Authentication authentication) {
        String adminActor = resolveAdminActor(authentication);
        AdminAnomalyDto.IncidentResponse response = adminAnomalyService.updateIncident(incidentId, request, adminActor);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/incidents/{incident-id}/actions")
    public ResponseEntity<?> applyAction(@Positive @PathVariable("incident-id") long incidentId,
                                          @Valid @RequestBody AdminAnomalyDto.IncidentActionRequest request,
                                          Authentication authentication) {
        String adminActor = resolveAdminActor(authentication);
        AdminAnomalyDto.IncidentResponse response = adminAnomalyService.applyAction(incidentId, request, adminActor);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/kpi")
    public ResponseEntity<?> getKpi(@RequestParam(defaultValue = "7") @Min(1) @Max(365) int days) {
        AdminAnomalyDto.KpiResponse response = adminAnomalyService.getKpi(days);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/operations/realtime")
    public ResponseEntity<?> getRealtimeOperations(@RequestParam(defaultValue = "60") @Min(1) @Max(1440) int minutes) {
        RealtimeOperationsDto.SummaryResponse response = realtimeOperationsService.summary(minutes);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/rules")
    public ResponseEntity<?> getRules() {
        List<AdminAnomalyDto.RuleResponse> response = adminAnomalyService.getRules();
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PutMapping("/rules")
    public ResponseEntity<?> upsertRule(@Valid @RequestBody AdminAnomalyDto.RuleUpsertRequest request,
                                        Authentication authentication) {
        String adminActor = resolveAdminActor(authentication);
        AdminAnomalyDto.RuleResponse response = adminAnomalyService.upsertRule(request, adminActor);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/report")
    public ResponseEntity<byte[]> exportReport(@RequestParam(defaultValue = "7") @Min(1) @Max(365) int days) {
        String csv = adminAnomalyService.exportCsv(days);
        String fileName = "anomaly-report-" + LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".csv";

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + fileName)
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    private String resolveAdminActor(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            return "unknown-admin";
        }
        return authentication.getName();
    }
}
