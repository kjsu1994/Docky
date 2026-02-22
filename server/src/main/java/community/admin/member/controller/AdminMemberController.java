package community.admin.member.controller;

import community.admin.member.dto.AdminMemberDto;
import community.admin.member.service.AdminMemberService;
import community.globaldto.SingleResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/members")
@RequiredArgsConstructor
public class AdminMemberController {

    private final AdminMemberService adminMemberService;

    @GetMapping("/{member-id}")
    public ResponseEntity<?> getMemberDetail(@PathVariable("member-id") long memberId) {
        AdminMemberDto.DetailResponse response = adminMemberService.getMemberDetail(memberId);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
