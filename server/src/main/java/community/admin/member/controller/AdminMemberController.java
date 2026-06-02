package community.admin.member.controller;

import community.admin.member.dto.AdminMemberDto;
import community.admin.member.service.AdminMemberService;
import community.common.dto.SingleResponseDto;
import community.common.web.ClientIpResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import javax.validation.constraints.Positive;

@RestController
@RequestMapping("/admin/members")
@RequiredArgsConstructor
@Validated
public class AdminMemberController {

    private final AdminMemberService adminMemberService;
    private final ClientIpResolver clientIpResolver;

    @GetMapping("/{member-id}")
    public ResponseEntity<?> getMemberDetail(@PathVariable("member-id") @Positive long memberId) {
        AdminMemberDto.DetailResponse response = adminMemberService.getMemberDetail(memberId);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PatchMapping("/{member-id}/level-exp")
    public ResponseEntity<?> adjustMemberLevelExp(@PathVariable("member-id") @Positive long memberId,
                                                  @Valid @RequestBody AdminMemberDto.LevelAdjustRequest requestBody,
                                                  HttpServletRequest request) {
        String sourceIp = clientIpResolver.resolve(request);
        return new ResponseEntity<>(
                new SingleResponseDto<>(adminMemberService.adjustMemberLevelExp(
                        memberId,
                        requestBody.getDeltaExp(),
                        requestBody.getReason(),
                        sourceIp
                )),
                HttpStatus.OK
        );
    }
}
