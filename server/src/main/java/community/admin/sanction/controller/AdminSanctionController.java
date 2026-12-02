package community.admin.sanction.controller;

import community.admin.sanction.dto.AdminSanctionDto;
import community.admin.sanction.service.AdminSanctionService;
import community.common.dto.SingleResponseDto;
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
@RequestMapping("/admin/sanctions")
@RequiredArgsConstructor
@Validated
public class AdminSanctionController {

    private final AdminSanctionService adminSanctionService;

    @GetMapping
    public ResponseEntity<?> getSanctions(@RequestParam(defaultValue = "ALL") String status,
                                          @RequestParam(defaultValue = "1") @Min(1) int page,
                                          @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        AdminSanctionDto.PageResponse response = adminSanctionService.getSanctions(status, page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/release-requests")
    public ResponseEntity<?> getPendingReleaseRequests(@RequestParam(defaultValue = "1") @Min(1) int page,
                                                       @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        AdminSanctionDto.ReleaseRequestPageResponse response = adminSanctionService.getPendingReleaseRequests(page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping
    public ResponseEntity<?> createSanction(@Valid @RequestBody AdminSanctionDto.CreateRequest request) {
        AdminSanctionDto.Response response = adminSanctionService.createSanction(request);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.CREATED);
    }

    @PatchMapping("/{sanction-id}/release")
    public ResponseEntity<?> releaseSanction(@PathVariable("sanction-id") @Positive long sanctionId,
                                             @Valid @RequestBody AdminSanctionDto.ReleaseRequest request) {
        AdminSanctionDto.Response response = adminSanctionService.releaseSanction(sanctionId, request);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
