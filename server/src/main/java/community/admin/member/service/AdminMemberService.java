package community.admin.member.service;

import community.admin.member.dto.AdminMemberDto;
import community.admin.sanction.repository.AdminSanctionRepository;
import community.board.repository.BoardRepository;
import community.comment.repository.CommentRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.dto.LevelDto;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.member.service.LevelService;
import community.admin.report.entity.ContentReport;
import community.admin.report.repository.ContentReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AdminMemberService {
    private static final int DETAIL_RECENT_LIMIT = 10;
    private static final PageRequest DETAIL_RECENT_PAGE = PageRequest.of(0, DETAIL_RECENT_LIMIT);

    private final MemberRepository memberRepository;
    private final BoardRepository boardRepository;
    private final CommentRepository commentRepository;
    private final AdminSanctionRepository adminSanctionRepository;
    private final ContentReportRepository contentReportRepository;
    private final LevelService levelService;

    public AdminMemberDto.DetailResponse getMemberDetail(long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));

        // 1. Member Info
        AdminMemberDto.MemberInfo info = new AdminMemberDto.MemberInfo(
                member.getMemberId(),
                member.getEmail(),
                member.getName(),
                member.getRoles(),
                member.getMemberStatus() != null ? member.getMemberStatus().name() : "ACTIVE",
                member.getPoint(),
                member.getTreeCount(),
                member.getBoardCount(),
                member.getCommentCount(),
                member.getCreatedAt(),
                member.getLevel() != null ? member.getLevel().getLevel() : null,
                member.getLevel() != null ? member.getLevel().getTotalExp() : null
        );

        // 2. Recent Boards (Top 10)
        List<AdminMemberDto.BoardSummary> recentBoards = boardRepository.findTop10ByMemberOrderByCreatedAtDescBoardIdDesc(member).stream()
                .map(b -> new AdminMemberDto.BoardSummary(b.getBoardId(), b.getTitle(), b.isHiddenYn(), b.getCreatedAt()))
                .collect(Collectors.toList());

        // 3. Recent Comments (Top 10)
        List<AdminMemberDto.CommentSummary> recentComments = commentRepository.findTop10ByMemberOrderByCreatedAtDescCommentIdDesc(member).stream()
                .map(c -> new AdminMemberDto.CommentSummary(c.getCommentId(), c.getBoard() != null ? c.getBoard().getBoardId() : null, c.getContents(), c.isHiddenYn(), c.getCreatedAt()))
                .collect(Collectors.toList());

        // 4. Sanctions
        List<AdminMemberDto.SanctionSummary> sanctions = adminSanctionRepository.findByTargetMemberOrderByCreatedAtDescSanctionIdDesc(member, DETAIL_RECENT_PAGE).stream()
                .map(s -> new AdminMemberDto.SanctionSummary(s.getSanctionId(), s.getSanctionStatus().name(), s.getReason(), s.getStartsAt(), s.getEndsAt(), s.getCreatedAt()))
                .collect(Collectors.toList());

        // 5. Made Reports
        List<AdminMemberDto.ReportSummary> madeReports = contentReportRepository.findByReporterMemberIdOrderByCreatedAtDescReportIdDesc(member.getMemberId(), DETAIL_RECENT_PAGE).getContent().stream()
                .map(r -> new AdminMemberDto.ReportSummary(r.getReportId(), r.getTargetType().name(), r.getTargetId(), r.getReason(), r.getReportStatus().name(), r.getCreatedAt()))
                .collect(Collectors.toList());

        // 6. Received Reports (Targeting user's boards or comments)
        List<AdminMemberDto.ReportSummary> receivedReports = new ArrayList<>();
        receivedReports.addAll(toReportSummaries(
                contentReportRepository.findByTargetTypeAndBoardAuthorMemberIdOrderByCreatedAtDescReportIdDesc(
                        ContentReport.ReportTargetType.BOARD,
                        member.getMemberId(),
                        DETAIL_RECENT_PAGE
                )
        ));
        receivedReports.addAll(toReportSummaries(
                contentReportRepository.findByTargetTypeAndCommentAuthorMemberIdOrderByCreatedAtDescReportIdDesc(
                        ContentReport.ReportTargetType.COMMENT,
                        member.getMemberId(),
                        DETAIL_RECENT_PAGE
                )
        ));
        
        // Sort received reports by date desc, then report id desc after merging board/comment report queries.
        receivedReports.sort((a, b) -> {
            int createdAtOrder = b.getCreatedAt().compareTo(a.getCreatedAt());
            if (createdAtOrder != 0) {
                return createdAtOrder;
            }
            return Long.compare(b.getReportId(), a.getReportId());
        });
        if (receivedReports.size() > DETAIL_RECENT_LIMIT) {
            receivedReports = new ArrayList<>(receivedReports.subList(0, DETAIL_RECENT_LIMIT));
        }

        return new AdminMemberDto.DetailResponse(info, recentBoards, recentComments, sanctions, receivedReports, madeReports);
    }

    private List<AdminMemberDto.ReportSummary> toReportSummaries(List<ContentReport> reports) {
        return reports.stream()
                .map(r -> new AdminMemberDto.ReportSummary(r.getReportId(), r.getTargetType().name(), r.getTargetId(), r.getReason(), r.getReportStatus().name(), r.getCreatedAt()))
                .collect(Collectors.toList());
    }

    @Transactional
    public LevelDto adjustMemberLevelExp(long memberId, int deltaExp, String reason, String sourceIp) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));
        levelService.grantManualAdjustment(member, deltaExp, reason, sourceIp);
        return levelService.toLevelDto(member.getLevel());
    }
}
