package community.member.privacy.controller;

import community.common.dto.SingleResponseDto;
import community.member.entity.Member;
import community.member.privacy.dto.MemberPrivacyDto;
import community.member.privacy.service.MemberPrivacyService;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/members/privacy")
@RequiredArgsConstructor
@Validated
public class MemberPrivacyController {
    private final MemberService memberService;
    private final MemberPrivacyService memberPrivacyService;

    @GetMapping("/summary")
    public ResponseEntity<?> getSummary() {
        Member member = memberService.loginMemberFindByToken();
        MemberPrivacyDto.SummaryResponse response = memberPrivacyService.getSummary(member);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PatchMapping("/consents")
    public ResponseEntity<?> updateConsent(@Valid @RequestBody MemberPrivacyDto.ConsentUpdateRequest requestBody) {
        Member member = memberService.loginMemberFindByToken();
        MemberPrivacyDto.ConsentUpdateResponse response = memberPrivacyService.updateConsent(member, requestBody);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping(value = "/export", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<MemberPrivacyDto.ExportResponse> exportData() {
        Member member = memberService.loginMemberFindByToken();
        MemberPrivacyDto.ExportResponse response = memberPrivacyService.exportData(member);
        String filename = "docky-privacy-export-" + member.getMemberId() + ".json";

        HttpHeaders headers = new HttpHeaders();
        headers.setCacheControl(CacheControl.noStore().getHeaderValue());
        headers.setPragma("no-cache");
        headers.setContentDisposition(ContentDisposition.attachment()
                .filename(filename, StandardCharsets.UTF_8)
                .build());

        return ResponseEntity.ok()
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .body(response);
    }
}
