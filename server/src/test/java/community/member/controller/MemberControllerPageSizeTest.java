package community.member.controller;

import community.auth.mfa.AdminMfaService;
import community.auth.session.AuthSessionService;
import community.board.service.S3Service;
import community.common.dto.MultiResponseDto;
import community.common.web.ClientIpResolver;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.dto.MemberDto;
import community.member.dto.LevelDto;
import community.member.entity.Member;
import community.member.mapper.MemberMapper;
import community.member.service.LevelService;
import community.member.service.AccountRecoveryService;
import community.member.service.MemberService;
import community.member.service.SignupVerificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MemberControllerPageSizeTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void memberListClampsRequestedPageSize() {
        MemberService memberService = mock(MemberService.class);
        MemberController controller = controller(memberService, mock(LevelService.class), mock(MemberMapper.class));
        when(memberService.findMembers(eq(null), any(Pageable.class), eq(false)))
                .thenReturn(new PageImpl<>(List.of()));

        controller.getMembersList(null, PageRequest.of(0, 1000));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(memberService).findMembers(eq(null), captor.capture(), eq(false));
        assertThat(captor.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    void memberListDropsUnsupportedSortAndUsesIndexedDefault() {
        MemberService memberService = mock(MemberService.class);
        MemberController controller = controller(memberService, mock(LevelService.class), mock(MemberMapper.class));
        when(memberService.findMembers(eq(null), any(Pageable.class), eq(false)))
                .thenReturn(new PageImpl<>(List.of()));

        controller.getMembersList(null, PageRequest.of(0, 10, Sort.by(Sort.Direction.ASC, "email")));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(memberService).findMembers(eq(null), captor.capture(), eq(false));
        assertThat(captor.getValue().getSort().getOrderFor("email")).isNull();
        assertThat(captor.getValue().getSort().getOrderFor("memberId").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    @SuppressWarnings("unchecked")
    void memberListHidesPrivateFieldsForRegularUsers() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("user@test.com", null, "ROLE_USER"));
        MemberService memberService = mock(MemberService.class);
        MemberController controller = controller(memberService, mock(LevelService.class), mock(MemberMapper.class));
        Member member = member(7L, "private@example.com", "Private User");
        member.setPhone("010-1234-5678");
        member.setAddress("private address");
        when(memberService.findMembers(eq("private@example.com"), any(Pageable.class), eq(false)))
                .thenReturn(new PageImpl<>(List.of(member)));

        ResponseEntity<?> response = controller.getMembersList("private@example.com", PageRequest.of(0, 10));
        MultiResponseDto<MemberDto.ListResponse> body = (MultiResponseDto<MemberDto.ListResponse>) response.getBody();

        verify(memberService).findMembers(eq("private@example.com"), any(Pageable.class), eq(false));
        assertThat(body.getData()).hasSize(1);
        assertThat(body.getData().get(0).getMemberId()).isEqualTo(7L);
        assertThat(body.getData().get(0).getName()).isEqualTo("Private User");
        assertThat(body.getData().get(0).getEmail()).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void memberListKeepsEmailSearchAndEmailFieldForAdmins() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("admin@test.com", null, "ROLE_ADMIN"));
        MemberService memberService = mock(MemberService.class);
        MemberController controller = controller(memberService, mock(LevelService.class), mock(MemberMapper.class));
        Member member = member(8L, "admin-visible@example.com", "Admin Visible");
        when(memberService.findMembers(eq("admin-visible@example.com"), any(Pageable.class), eq(true)))
                .thenReturn(new PageImpl<>(List.of(member)));

        ResponseEntity<?> response = controller.getMembersList("admin-visible@example.com", PageRequest.of(0, 10));
        MultiResponseDto<MemberDto.ListResponse> body = (MultiResponseDto<MemberDto.ListResponse>) response.getBody();

        verify(memberService).findMembers(eq("admin-visible@example.com"), any(Pageable.class), eq(true));
        assertThat(body.getData()).hasSize(1);
        assertThat(body.getData().get(0).getEmail()).isEqualTo("admin-visible@example.com");
    }

    @Test
    void levelRankPageClampsRequestedPageSizeAndUsesFixedRankSort() {
        LevelService levelService = mock(LevelService.class);
        MemberMapper mapper = mock(MemberMapper.class);
        MemberController controller = controller(mock(MemberService.class), levelService, mapper);

        when(levelService.levelRanks(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        when(mapper.levelsToLevelResponseList(List.of())).thenReturn(List.of());

        controller.rankBoards(PageRequest.of(0, 1000, Sort.by("userName")));

        ArgumentCaptor<Pageable> levelCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(levelService).levelRanks(levelCaptor.capture());
        assertThat(levelCaptor.getValue().getPageSize()).isEqualTo(100);
        assertThat(levelCaptor.getValue().getSort().getOrderFor("totalExp").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(levelCaptor.getValue().getSort().getOrderFor("level").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(levelCaptor.getValue().getSort().getOrderFor("levelId").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(levelCaptor.getValue().getSort().getOrderFor("userName")).isNull();
    }

    @Test
    void levelHistoryClampsRequestedPageSize() {
        MemberService memberService = mock(MemberService.class);
        LevelService levelService = mock(LevelService.class);
        MemberController controller = controller(memberService, levelService, mock(MemberMapper.class));
        Member member = new Member();
        member.setMemberId(7L);

        when(memberService.loginMemberFindByToken()).thenReturn(member);
        when(levelService.getMyHistory(eq(7L), any(Pageable.class)))
                .thenReturn(new PageImpl<LevelDto.HistoryResponse>(List.of()));

        controller.myLevelHistory(1, 500);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(levelService).getMyHistory(eq(7L), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(50);
        assertThat(captor.getValue().getSort().getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(captor.getValue().getSort().getOrderFor("ledgerId").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    @SuppressWarnings("unchecked")
    void checkEmailRecordsLookupRateLimitBeforeAvailabilityQuery() {
        MemberService memberService = mock(MemberService.class);
        SignupVerificationService signupVerificationService = mock(SignupVerificationService.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        MemberController controller = controller(
                memberService,
                mock(LevelService.class),
                mock(MemberMapper.class),
                signupVerificationService,
                mock(AccountRecoveryService.class),
                clientIpResolver
        );
        MockHttpServletRequest request = new MockHttpServletRequest();
        when(clientIpResolver.resolve(request)).thenReturn("203.0.113.21");
        when(memberService.isEmailAvailable("new@example.com")).thenReturn(true);

        ResponseEntity<?> response = controller.checkEmailDuplicate("new@example.com", request);
        var body = (community.common.dto.SingleResponseDto<MemberDto.EmailCheckResponse>) response.getBody();

        verify(signupVerificationService).recordEmailAvailabilityCheck("new@example.com", "203.0.113.21");
        verify(memberService).isEmailAvailable("new@example.com");
        assertThat(body.getData().isAvailable()).isTrue();
    }

    @Test
    void checkEmailRateLimitSkipsAvailabilityQuery() {
        MemberService memberService = mock(MemberService.class);
        SignupVerificationService signupVerificationService = mock(SignupVerificationService.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        MemberController controller = controller(
                memberService,
                mock(LevelService.class),
                mock(MemberMapper.class),
                signupVerificationService,
                mock(AccountRecoveryService.class),
                clientIpResolver
        );
        MockHttpServletRequest request = new MockHttpServletRequest();
        when(clientIpResolver.resolve(request)).thenReturn("203.0.113.21");
        doThrow(new BusinessLogicException(ExceptionCode.EMAIL_VERIFICATION_REQUEST_RATE_LIMITED))
                .when(signupVerificationService).recordEmailAvailabilityCheck("scan@example.com", "203.0.113.21");

        assertThatThrownBy(() -> controller.checkEmailDuplicate("scan@example.com", request))
                .isInstanceOf(BusinessLogicException.class);

        verify(memberService, never()).isEmailAvailable(any());
    }

    private MemberController controller(MemberService memberService, LevelService levelService, MemberMapper mapper) {
        return controller(
                memberService,
                levelService,
                mapper,
                mock(SignupVerificationService.class),
                mock(AccountRecoveryService.class),
                mock(ClientIpResolver.class)
        );
    }

    private MemberController controller(MemberService memberService,
                                        LevelService levelService,
                                        MemberMapper mapper,
                                        SignupVerificationService signupVerificationService,
                                        AccountRecoveryService accountRecoveryService,
                                        ClientIpResolver clientIpResolver) {
        return new MemberController(
                memberService,
                mapper,
                levelService,
                mock(S3Service.class),
                signupVerificationService,
                accountRecoveryService,
                mock(AuthSessionService.class),
                mock(AdminMfaService.class),
                clientIpResolver
        );
    }

    private Member member(long memberId, String email, String name) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setEmail(email);
        member.setName(name);
        return member;
    }
}
