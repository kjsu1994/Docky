package community.member.controller;

import community.board.service.S3Service;
import community.common.web.ClientIpResolver;
import community.member.dto.LevelDto;
import community.member.entity.Member;
import community.member.mapper.MemberMapper;
import community.member.service.LevelService;
import community.member.service.MemberService;
import community.member.service.SignupVerificationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MemberControllerPageSizeTest {

    @Test
    void memberListClampsRequestedPageSize() {
        MemberService memberService = mock(MemberService.class);
        MemberController controller = controller(memberService, mock(LevelService.class), mock(MemberMapper.class));
        when(memberService.findMembers(eq(null), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        controller.getMembersList(null, PageRequest.of(0, 1000));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(memberService).findMembers(eq(null), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(100);
    }

    @Test
    void memberListDropsUnsupportedSortAndUsesIndexedDefault() {
        MemberService memberService = mock(MemberService.class);
        MemberController controller = controller(memberService, mock(LevelService.class), mock(MemberMapper.class));
        when(memberService.findMembers(eq(null), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        controller.getMembersList(null, PageRequest.of(0, 10, Sort.by(Sort.Direction.ASC, "email")));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(memberService).findMembers(eq(null), captor.capture());
        assertThat(captor.getValue().getSort().getOrderFor("email")).isNull();
        assertThat(captor.getValue().getSort().getOrderFor("memberId").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void rankPagesClampRequestedPageSizeAndUseFixedRankSorts() {
        MemberService memberService = mock(MemberService.class);
        LevelService levelService = mock(LevelService.class);
        MemberMapper mapper = mock(MemberMapper.class);
        MemberController controller = controller(memberService, levelService, mapper);

        when(memberService.memberPage(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        when(levelService.levelRanks(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        when(mapper.membersToDonationRanks(List.of())).thenReturn(List.of());
        when(mapper.levelsToLevelResponseList(List.of())).thenReturn(List.of());

        controller.donationRanks(PageRequest.of(0, 1000, Sort.by("email")));
        controller.rankBoards(PageRequest.of(0, 1000, Sort.by("userName")));

        ArgumentCaptor<Pageable> memberCaptor = ArgumentCaptor.forClass(Pageable.class);
        ArgumentCaptor<Pageable> levelCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(memberService).memberPage(memberCaptor.capture());
        verify(levelService).levelRanks(levelCaptor.capture());
        assertThat(memberCaptor.getValue().getPageSize()).isEqualTo(100);
        assertThat(levelCaptor.getValue().getPageSize()).isEqualTo(100);
        assertThat(memberCaptor.getValue().getSort().getOrderFor("treeCount").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(memberCaptor.getValue().getSort().getOrderFor("memberId").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(memberCaptor.getValue().getSort().getOrderFor("email")).isNull();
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

    private MemberController controller(MemberService memberService, LevelService levelService, MemberMapper mapper) {
        return new MemberController(
                memberService,
                mapper,
                levelService,
                mock(S3Service.class),
                mock(SignupVerificationService.class),
                mock(ClientIpResolver.class)
        );
    }
}
