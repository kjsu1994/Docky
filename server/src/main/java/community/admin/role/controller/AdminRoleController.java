package community.admin.role.controller;

import community.admin.role.dto.AdminRoleDto;
import community.admin.role.service.AdminRoleService;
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
@RequestMapping("/admin/roles")
@RequiredArgsConstructor
@Validated
public class AdminRoleController {

    private final AdminRoleService adminRoleService;

    @GetMapping("/members")
    public ResponseEntity<?> getRoleMembers(@RequestParam(required = false) String keyword,
                                            @RequestParam(defaultValue = "1") @Min(1) int page,
                                            @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        AdminRoleDto.RoleMemberPageResponse response = adminRoleService.getRoleMembers(keyword, page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PatchMapping("/members/{member-id}")
    public ResponseEntity<?> patchMemberRoles(@PathVariable("member-id") @Positive long memberId,
                                              @Valid @RequestBody AdminRoleDto.RoleUpdateRequest request) {
        AdminRoleDto.RoleUpdateResponse response = adminRoleService.updateMemberRoles(memberId, request);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/audits")
    public ResponseEntity<?> getRoleAudits(@RequestParam(defaultValue = "1") @Min(1) int page,
                                           @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        AdminRoleDto.RoleAuditPageResponse response = adminRoleService.getRoleAudits(page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
