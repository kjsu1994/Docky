package community.admin.audit.controller;

import community.admin.audit.dto.AdminAuditDto;
import community.admin.audit.service.AdminAuditService;
import community.common.dto.SingleResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;

@RestController
@RequestMapping("/admin/audits")
@RequiredArgsConstructor
@Validated
public class AdminAuditController {

    private final AdminAuditService adminAuditService;

    @GetMapping
    public ResponseEntity<?> getAudits(@RequestParam(defaultValue = "ALL") String type,
                                       @RequestParam(defaultValue = "1") @Min(1) int page,
                                       @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        AdminAuditDto.PageResponse response = adminAuditService.getAudits(type, page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
