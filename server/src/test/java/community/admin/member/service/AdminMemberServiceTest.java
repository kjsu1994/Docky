package community.admin.member.service;

import community.admin.member.dto.AdminMemberDto;
import community.admin.report.entity.ContentReport;
import community.admin.report.repository.ContentReportRepository;
import community.admin.sanction.repository.AdminSanctionRepository;
import community.board.repository.BoardRepository;
import community.comment.repository.CommentRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.member.service.LevelService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminMemberServiceTest {

    @Test
    void memberDetailFetchesReceivedReportsWithAuthorSubqueries() {
        MemberRepository memberRepository = mock(MemberRepository.class);
        BoardRepository boardRepository = mock(BoardRepository.class);
        CommentRepository commentRepository = mock(CommentRepository.class);
        AdminSanctionRepository adminSanctionRepository = mock(AdminSanctionRepository.class);
        ContentReportRepository contentReportRepository = mock(ContentReportRepository.class);
        AdminMemberService service = new AdminMemberService(
                memberRepository,
                boardRepository,
                commentRepository,
                adminSanctionRepository,
                contentReportRepository,
                mock(LevelService.class)
        );

        Member member = new Member();
        member.setMemberId(7L);
        member.setEmail("admin-detail@test.com");
        member.setName("관리 대상");
        member.setRoles(List.of("ROLE_USER"));

        LocalDateTime sameCreatedAt = LocalDateTime.now();
        ContentReport boardReport = report(101L, ContentReport.ReportTargetType.BOARD, 501L, sameCreatedAt);
        ContentReport commentReport = report(102L, ContentReport.ReportTargetType.COMMENT, 601L, sameCreatedAt);

        when(memberRepository.findById(7L)).thenReturn(Optional.of(member));
        when(boardRepository.findTop10ByMemberOrderByCreatedAtDescBoardIdDesc(member)).thenReturn(List.of());
        when(commentRepository.findTop10ByMemberOrderByCreatedAtDescCommentIdDesc(member)).thenReturn(List.of());
        when(adminSanctionRepository.findByTargetMemberOrderByCreatedAtDescSanctionIdDesc(eq(member), any(Pageable.class))).thenReturn(List.of());
        when(contentReportRepository.findByReporterMemberIdOrderByCreatedAtDescReportIdDesc(eq(7L), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        when(contentReportRepository.findByTargetTypeAndBoardAuthorMemberIdOrderByCreatedAtDescReportIdDesc(
                ContentReport.ReportTargetType.BOARD,
                7L,
                Pageable.ofSize(10)
        )).thenReturn(List.of(boardReport));
        when(contentReportRepository.findByTargetTypeAndCommentAuthorMemberIdOrderByCreatedAtDescReportIdDesc(
                ContentReport.ReportTargetType.COMMENT,
                7L,
                Pageable.ofSize(10)
        )).thenReturn(List.of(commentReport));

        AdminMemberDto.DetailResponse response = service.getMemberDetail(7L);

        assertThat(response.getReceivedReports())
                .extracting(AdminMemberDto.ReportSummary::getReportId)
                .containsExactly(102L, 101L);
        verify(contentReportRepository).findByTargetTypeAndBoardAuthorMemberIdOrderByCreatedAtDescReportIdDesc(
                ContentReport.ReportTargetType.BOARD,
                7L,
                Pageable.ofSize(10)
        );
        verify(contentReportRepository).findByTargetTypeAndCommentAuthorMemberIdOrderByCreatedAtDescReportIdDesc(
                ContentReport.ReportTargetType.COMMENT,
                7L,
                Pageable.ofSize(10)
        );
    }

    private ContentReport report(Long id, ContentReport.ReportTargetType targetType, Long targetId, LocalDateTime createdAt) {
        ContentReport report = new ContentReport();
        report.setReportId(id);
        report.setTargetType(targetType);
        report.setTargetId(targetId);
        report.setReason("관리자 상세 검증");
        report.setReportStatus(ContentReport.ReportStatus.OPEN);
        ReflectionTestUtils.setField(report, "createdAt", createdAt);
        return report;
    }
}
