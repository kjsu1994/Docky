package community.member.controller;

import community.board.service.S3Service;
import community.globaldto.SingleResponseDto;
import community.member.dto.LevelDto;
import community.member.dto.MemberDto;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.mapper.MemberMapper;
import community.member.service.LevelService;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.validation.Valid;
import javax.validation.constraints.Positive;
import java.util.List;

import community.globaldto.MultiResponseDto;
import java.util.stream.Collectors;

@RequestMapping("/members")
@RestController
@Validated
@ToString
@Slf4j
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;
    private final MemberMapper mapper;
    private final LevelService levelService;
    private final S3Service s3Service;

    @PostMapping
    public ResponseEntity postMember(@Valid @RequestBody MemberDto.Post requestBody){
        Member member=mapper.memberPostToMember(requestBody);
        Member createdMember=memberService.createMember(member);

        Level level = levelService.memberlevel(createdMember); //만들어진 회원에 대한 레벨테이블
        LevelDto levelResponse = mapper.levelToLevelResponse(level); // 해당 레벨 리스폰스

        return new ResponseEntity<>(new SingleResponseDto<>(mapper.memberToMemberResponse(createdMember, levelResponse)), HttpStatus.CREATED);
    }
    @PostMapping("/uploadProfile")
    public ResponseEntity postProfile(@ModelAttribute MultipartFile[] file) throws Exception {
        Member uploadProfile=s3Service.userProfile(file);

        Level level = levelService.memberlevel(uploadProfile); //만들어진 회원에 대한 레벨테이블
        LevelDto levelResponse = mapper.levelToLevelResponse(level); // 해당 레벨 리스폰스

        return new ResponseEntity<>(new SingleResponseDto<>(mapper.memberToMemberResponse(uploadProfile, levelResponse)), HttpStatus.OK);
    }

    @PostMapping("/donation") // 나무심기 버튼용
    public ResponseEntity postDonation(){
        Member member = memberService.donateTree();

        Level level = levelService.memberlevel(member);
        LevelDto levelResponse = mapper.levelToLevelResponse(level);

        MemberDto.Response response = mapper.memberToMemberResponse(member, levelResponse);

        return new ResponseEntity<>(response,HttpStatus.OK);
    }

    @PatchMapping("/{member-id}")
    public ResponseEntity patchMember(@PathVariable("member-id") @Positive long memberId,
                                      @Valid @RequestBody MemberDto.Patch requestBody){

        Member member=mapper.memberPatchToMember(requestBody);
        member.setMemberId(memberId);
        Member updatedMember=memberService.updateMember(member);

        Level level = levelService.memberlevel(updatedMember);
        LevelDto levelResponse = mapper.levelToLevelResponse(level);

        MemberDto.Response response= mapper.memberToMemberResponse(updatedMember, levelResponse);

        return new ResponseEntity<>(response,HttpStatus.OK);
    }

    @GetMapping
    public ResponseEntity getMember(){
        Member member=memberService.loginMemberFindByToken();

        Level level = levelService.memberlevel(member);
        LevelDto levelResponse = mapper.levelToLevelResponse(level);

        return new ResponseEntity<>(
                mapper.memberToMemberResponse(member, levelResponse),HttpStatus.OK
        );
    }

    /**
     * 회원 검색 및 전체 목록 조회
     * @param keyword 이름 또는 이메일 검색어 (선택)
     */
    @GetMapping("/list")
    public ResponseEntity getMembersList(@RequestParam(required = false) String keyword,
                                         @PageableDefault(size = 10, sort = "memberId", direction = Sort.Direction.DESC) Pageable pageable) {
        Page<Member> memberPage = memberService.findMembers(keyword, pageable);
        List<Member> members = memberPage.getContent();

        // 랭킹 정보 제외하고 기본 회원 정보만 매핑
        List<MemberDto.Response> response = members.stream()
                .map(member -> mapper.memberToMemberResponse(member, null))
                .collect(Collectors.toList());

        return new ResponseEntity<>(new MultiResponseDto<>(response, memberPage), HttpStatus.OK);
    }

    @DeleteMapping
    public ResponseEntity deleteMember(){
        memberService.deleteMember();
        return new ResponseEntity<>("회원탈퇴 완료.",HttpStatus.NO_CONTENT);
    }

    /*기부 랭킹 페이지*/
    @GetMapping("/donationRanks")
    public ResponseEntity<?> donationRanks(
            @PageableDefault(size = 10, sort = {"treeCount", "memberId"}, direction = Sort.Direction.DESC) Pageable pageable) //페이지 기본값
    {
        // 동점자 발생 시 memberId로 정렬해 결과 순서를 고정
        Page<Member> memberPage = memberService.memberPage(pageable);
        List<Member> members = memberPage.getContent();
        List<MemberDto.donationRanks> response = mapper.membersToDonationRanks(members);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    /*레벨 랭킹 페이지*/
    @GetMapping("/levelRanks")
    public ResponseEntity<?> rankBoards(
            @PageableDefault(size = 10, sort = {"totalExp", "level", "levelId"}, direction = Sort.Direction.DESC) Pageable pageable) //페이지 기본값
    {
        // totalExp 동점 시 level, levelId 순으로 정렬해 응답 안정성 확보
        Page<Level> levelPage = levelService.levelRanks(pageable);
        List<Level> levels = levelPage.getContent();
        List<LevelDto> response = mapper.levelsToLevelResponseList(levels);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }
}
