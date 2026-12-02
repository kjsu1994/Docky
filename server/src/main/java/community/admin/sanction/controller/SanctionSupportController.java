package community.admin.sanction.controller;

import community.admin.sanction.dto.AdminSanctionDto;
import community.admin.sanction.service.AdminSanctionService;
import community.common.dto.SingleResponseDto;
import community.common.web.ClientIpResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import javax.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/sanctions")
@RequiredArgsConstructor
@Validated
public class SanctionSupportController {

    private final AdminSanctionService adminSanctionService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/release-request")
    public ResponseEntity<?> createReleaseRequest(@Valid @RequestBody AdminSanctionDto.ReleaseRequestCreateRequest request,
                                                  HttpServletRequest httpServletRequest) {
        AdminSanctionDto.ReleaseRequestCreateResponse response =
                adminSanctionService.createReleaseRequest(request, clientIpResolver.resolve(httpServletRequest));
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.CREATED);
    }
}
