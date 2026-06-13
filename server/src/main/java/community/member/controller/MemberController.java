package community.member.controller;

import community.board.service.S3Service;
import community.auth.mfa.AdminMfaDto;
import community.auth.mfa.AdminMfaService;
import community.auth.session.AuthSessionDto;
import community.auth.session.AuthSessionService;
import community.common.dto.MultiResponseDto;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.common.dto.SingleResponseDto;
import community.common.web.ClientIpResolver;
import community.member.dto.LevelDto;
import community.member.dto.MemberDto;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.mapper.MemberMapper;
import community.member.service.LevelService;
import community.member.service.AccountRecoveryService;
import community.member.service.MemberService;
import community.member.service.SignupVerificationService;
import community.member.support.ProfileUrlNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import javax.validation.constraints.Email;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@RequestMapping("/members")
@RestController
@Validated
@ToString
@Slf4j
@RequiredArgsConstructor
public class MemberController {
    private static final int MEMBER_LIST_PAGE_SIZE_MAX = 100;
    private static final int RANK_PAGE_SIZE_MAX = 100;
    private static final int LEVEL_HISTORY_PAGE_SIZE_MAX = 50;
    private static final Sort MEMBER_LIST_DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "memberId");
    private static final Sort LEVEL_RANK_SORT = Sort.by(
            Sort.Order.desc("totalExp"),
            Sort.Order.desc("level"),
            Sort.Order.desc("levelId")
    );
    private static final Sort LEVEL_HISTORY_SORT = Sort.by(
            Sort.Order.desc("createdAt"),
            Sort.Order.desc("ledgerId")
    );
    private static final Set<String> MEMBER_LIST_SORT_FIELDS = Set.of("memberId");

    private final MemberService memberService;
    private final MemberMapper mapper;
    private final LevelService levelService;
    private final S3Service s3Service;
    private final SignupVerificationService signupVerificationService;
    private final AccountRecoveryService accountRecoveryService;
    private final AuthSessionService authSessionService;
    private final AdminMfaService adminMfaService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping
    public ResponseEntity<?> postMember(@Valid @RequestBody MemberDto.Post requestBody) {
        Member member = mapper.memberPostToMember(requestBody);
        Member createdMember = memberService.createMember(member);

        Level level = levelService.memberlevel(createdMember);
        LevelDto levelResponse = levelService.toLevelDto(level);
        return new ResponseEntity<>(
                new SingleResponseDto<>(mapper.memberToMemberResponse(createdMember, levelResponse)),
                HttpStatus.CREATED
        );
    }

    @GetMapping("/check-email")
    public ResponseEntity<?> checkEmailDuplicate(@RequestParam("email") @Email @Size(max = 100) String email,
                                                 HttpServletRequest httpServletRequest) {
        signupVerificationService.recordEmailAvailabilityCheck(email, clientIpResolver.resolve(httpServletRequest));
        boolean available = memberService.isEmailAvailable(email);
        return new ResponseEntity<>(
                new SingleResponseDto<>(new MemberDto.EmailCheckResponse(email, available, !available)),
                HttpStatus.OK
        );
    }

    @PostMapping("/email-verification/send")
    public ResponseEntity<?> sendEmailVerification(@Valid @RequestBody MemberDto.EmailVerificationSendRequest requestBody,
                                                   HttpServletRequest httpServletRequest) {
        MemberDto.EmailVerificationSendResponse response =
                signupVerificationService.sendVerificationCode(
                        requestBody.getEmail(),
                        clientIpResolver.resolve(httpServletRequest)
                );
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/email-verification/confirm")
    public ResponseEntity<?> confirmEmailVerification(@Valid @RequestBody MemberDto.EmailVerificationConfirmRequest requestBody) {
        MemberDto.EmailVerificationConfirmResponse response =
                signupVerificationService.confirmVerificationCode(requestBody.getEmail(), requestBody.getCode());
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/account-recovery/find-id")
    public ResponseEntity<?> findId(@Valid @RequestBody MemberDto.FindIdRequest requestBody,
                                    HttpServletRequest httpServletRequest) {
        MemberDto.FindIdResponse response = accountRecoveryService.findIds(
                requestBody,
                clientIpResolver.resolve(httpServletRequest)
        );
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/account-recovery/password-reset/send")
    public ResponseEntity<?> sendPasswordResetVerification(@Valid @RequestBody MemberDto.PasswordResetSendRequest requestBody,
                                                           HttpServletRequest httpServletRequest) {
        MemberDto.AccountRecoveryAcceptedResponse response =
                accountRecoveryService.sendPasswordResetVerification(
                        requestBody.getEmail(),
                        clientIpResolver.resolve(httpServletRequest)
                );
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/account-recovery/password-reset/confirm")
    public ResponseEntity<?> confirmPasswordResetVerification(@Valid @RequestBody MemberDto.PasswordResetConfirmRequest requestBody) {
        MemberDto.PasswordResetConfirmResponse response =
                accountRecoveryService.confirmPasswordResetVerification(requestBody.getEmail(), requestBody.getCode());
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/account-recovery/password-reset/temporary-password")
    public ResponseEntity<?> issueTemporaryPassword(@Valid @RequestBody MemberDto.TemporaryPasswordIssueRequest requestBody,
                                                    HttpServletRequest httpServletRequest) {
        MemberDto.TemporaryPasswordIssueResponse response =
                accountRecoveryService.issueTemporaryPassword(
                        requestBody.getEmail(),
                        clientIpResolver.resolve(httpServletRequest)
                );
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/password/change-required")
    public ResponseEntity<?> changeRequiredPassword(@Valid @RequestBody MemberDto.RequiredPasswordChangeRequest requestBody) {
        Member member = memberService.loginMemberFindByToken();
        MemberDto.RequiredPasswordChangeResponse response =
                accountRecoveryService.changeRequiredPassword(member.getMemberId(), requestBody);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/sessions")
    public ResponseEntity<?> getLoginSessions(HttpServletRequest httpServletRequest) {
        Member member = memberService.loginMemberFindByToken();
        AuthSessionDto.SessionListResponse response = authSessionService.listSessions(member, httpServletRequest);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/sessions/logout-others")
    public ResponseEntity<?> logoutOtherSessions(HttpServletRequest httpServletRequest) {
        Member member = memberService.loginMemberFindByToken();
        AuthSessionDto.SessionMutationResponse response = authSessionService.logoutOtherSessions(member, httpServletRequest);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<?> revokeSession(@PathVariable String sessionId, HttpServletRequest httpServletRequest) {
        Member member = memberService.loginMemberFindByToken();
        AuthSessionDto.SessionMutationResponse response = authSessionService.revokeSession(member, sessionId, httpServletRequest);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/admin-mfa/status")
    public ResponseEntity<?> adminMfaStatus(HttpServletRequest httpServletRequest) {
        Member member = memberService.loginMemberFindByToken();
        AdminMfaDto.StatusResponse response = adminMfaService.status(member, httpServletRequest);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/admin-mfa/send")
    public ResponseEntity<?> sendAdminMfa(HttpServletRequest httpServletRequest) {
        Member member = memberService.loginMemberFindByToken();
        AdminMfaDto.SendResponse response = adminMfaService.send(member, httpServletRequest);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/admin-mfa/confirm")
    public ResponseEntity<?> confirmAdminMfa(@Valid @RequestBody AdminMfaDto.ConfirmRequest requestBody,
                                             HttpServletRequest httpServletRequest) {
        Member member = memberService.loginMemberFindByToken();
        AdminMfaDto.ConfirmResponse response = adminMfaService.confirm(member, httpServletRequest, requestBody.getCode());
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/uploadProfile")
    public ResponseEntity<?> postProfile(@ModelAttribute MultipartFile[] file) throws Exception {
        Member uploadProfile = s3Service.userProfile(file);
        Level level = levelService.memberlevel(uploadProfile);
        LevelDto levelResponse = levelService.toLevelDto(level);
        return new ResponseEntity<>(
                new SingleResponseDto<>(mapper.memberToMemberResponse(uploadProfile, levelResponse)),
                HttpStatus.OK
        );
    }

    @PatchMapping("/{member-id}")
    public ResponseEntity<?> patchMember(@PathVariable("member-id") @Positive long memberId,
                                         @Valid @RequestBody MemberDto.Patch requestBody) {
        Member member = mapper.memberPatchToMember(requestBody);
        member.setMemberId(memberId);
        Member updatedMember = memberService.updateMember(member);

        Level level = levelService.memberlevel(updatedMember);
        LevelDto levelResponse = levelService.toLevelDto(level);
        MemberDto.Response response = mapper.memberToMemberResponse(updatedMember, levelResponse);
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @GetMapping
    public ResponseEntity<?> getMember() {
        Member member = memberService.loginMemberFindByToken();
        Level level = levelService.memberlevel(member);
        LevelDto levelResponse = levelService.toLevelDto(level);
        return new ResponseEntity<>(mapper.memberToMemberResponse(member, levelResponse), HttpStatus.OK);
    }

    @GetMapping("/list")
    public ResponseEntity<?> getMembersList(@RequestParam(required = false) String keyword,
                                            @PageableDefault(size = 10, sort = "memberId", direction = Sort.Direction.DESC) Pageable pageable) {
        boolean includePrivateFields = canViewMemberPrivateListFields();
        Page<Member> memberPage = memberService.findMembers(
                keyword,
                clampPageableWithAllowedSort(pageable, MEMBER_LIST_PAGE_SIZE_MAX, MEMBER_LIST_DEFAULT_SORT, MEMBER_LIST_SORT_FIELDS),
                includePrivateFields
        );
        List<MemberDto.ListResponse> response = memberPage.getContent().stream()
                .map(member -> memberListResponse(member, includePrivateFields))
                .collect(Collectors.toList());
        return new ResponseEntity<>(new MultiResponseDto<>(response, memberPage), HttpStatus.OK);
    }

    @DeleteMapping
    public ResponseEntity<?> deleteMember() {
        memberService.deleteMember();
        return ResponseEntity.noContent().build();
    }
    @PostMapping("/withdraw/reauth")
    public ResponseEntity<?> grantWithdrawReauth() {
        Member member = memberService.loginMemberFindByToken();
        if (member.getAuthProvider() == null || member.getAuthProvider() == Member.AuthProvider.LOCAL) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        memberService.grantWithdrawReauth(member.getMemberId());
        return new ResponseEntity<>(new SingleResponseDto<>("OAuth 재인증이 확인되었습니다."), HttpStatus.OK);

    }

    @GetMapping("/levelRanks")
    public ResponseEntity<?> rankBoards(
            @PageableDefault(size = 10, sort = {"totalExp", "level", "levelId"}, direction = Sort.Direction.DESC) Pageable pageable
    ) {
        Page<Level> levelPage = levelService.levelRanks(clampPageable(pageable, RANK_PAGE_SIZE_MAX, LEVEL_RANK_SORT));
        List<LevelDto> response = levelPage.getContent().stream()
                .map(levelService::toLevelDto)
                .collect(Collectors.toList());
        return new ResponseEntity<>(response, HttpStatus.OK);
    }

    @GetMapping("/level")
    public ResponseEntity<?> myLevelSummary() {
        Member member = memberService.loginMemberFindByToken();
        Level level = levelService.memberlevel(member);
        LevelDto response = levelService.toLevelDto(level);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/level/history")
    public ResponseEntity<?> myLevelHistory(@RequestParam(defaultValue = "1") @Min(1) int page,
                                            @RequestParam(defaultValue = "20") @Min(1) @Max(LEVEL_HISTORY_PAGE_SIZE_MAX) int size) {
        Member member = memberService.loginMemberFindByToken();
        int safeSize = Math.min(Math.max(size, 1), LEVEL_HISTORY_PAGE_SIZE_MAX);
        Pageable pageable = PageRequest.of(Math.max(page - 1, 0), safeSize, LEVEL_HISTORY_SORT);
        Page<LevelDto.HistoryResponse> historyPage = levelService.getMyHistory(member.getMemberId(), pageable);
        return new ResponseEntity<>(new MultiResponseDto<>(historyPage.getContent(), historyPage), HttpStatus.OK);
    }

    private Pageable clampPageable(Pageable pageable, int maxSize, Sort fixedSort) {
        int safePage = Math.max(0, pageable.getPageNumber());
        int safeSize = Math.min(Math.max(1, pageable.getPageSize()), maxSize);
        return PageRequest.of(safePage, safeSize, fixedSort);
    }

    private Pageable clampPageableWithAllowedSort(Pageable pageable, int maxSize, Sort fallbackSort, Set<String> allowedSortFields) {
        int safePage = Math.max(0, pageable.getPageNumber());
        int safeSize = Math.min(Math.max(1, pageable.getPageSize()), maxSize);
        Sort requestedSort = pageable.getSort();
        if (requestedSort.isUnsorted()) {
            return PageRequest.of(safePage, safeSize, fallbackSort);
        }

        List<Sort.Order> safeOrders = requestedSort.stream()
                .filter(order -> allowedSortFields.contains(order.getProperty()))
                .map(order -> new Sort.Order(order.getDirection(), order.getProperty()))
                .collect(Collectors.toList());
        return PageRequest.of(safePage, safeSize, safeOrders.isEmpty() ? fallbackSort : Sort.by(safeOrders));
    }

    private MemberDto.ListResponse memberListResponse(Member member, boolean includePrivateFields) {
        return new MemberDto.ListResponse(
                member.getMemberId(),
                includePrivateFields ? member.getEmail() : null,
                member.getName(),
                ProfileUrlNormalizer.normalize(member.getProfileUrl())
        );
    }

    private boolean canViewMemberPrivateListFields() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(role -> "ROLE_ADMIN".equals(role) || "ROLE_MASTER".equals(role));
    }
}
