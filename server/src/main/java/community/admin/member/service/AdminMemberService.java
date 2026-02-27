package community.admin.member.service;

import community.admin.member.dto.AdminMemberDto;
import community.admin.sanction.repository.AdminSanctionRepository;
import community.board.entity.Board;
import community.board.repository.BoardRepository;
import community.comment.entity.Comment;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AdminMemberService {

    private static final int ORACLE_IN_CLAUSE_SAFE_CHUNK_SIZE = 900;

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
        List<AdminMemberDto.BoardSummary> recentBoards = boardRepository.findTop10ByMemberOrderByCreatedAtDesc(member).stream()
                .map(b -> new AdminMemberDto.BoardSummary(b.getBoardId(), b.getTitle(), b.isHiddenYn(), b.getCreatedAt()))
                .collect(Collectors.toList());

        // 3. Recent Comments (Top 10)
        List<AdminMemberDto.CommentSummary> recentComments = commentRepository.findTop10ByMemberOrderByCreatedAtDesc(member).stream()
                .map(c -> new AdminMemberDto.CommentSummary(c.getCommentId(), c.getBoard() != null ? c.getBoard().getBoardId() : null, c.getContents(), c.isHiddenYn(), c.getCreatedAt()))
                .collect(Collectors.toList());

        // 4. Sanctions
        List<AdminMemberDto.SanctionSummary> sanctions = adminSanctionRepository.findByTargetMemberOrderByCreatedAtDesc(member).stream()
                .map(s -> new AdminMemberDto.SanctionSummary(s.getSanctionId(), s.getSanctionStatus().name(), s.getReason(), s.getStartsAt(), s.getEndsAt(), s.getCreatedAt()))
                .collect(Collectors.toList());

        // 5. Made Reports
        List<AdminMemberDto.ReportSummary> madeReports = contentReportRepository.findByReporterMemberIdOrderByCreatedAtDesc(member.getMemberId()).stream()
                .map(r -> new AdminMemberDto.ReportSummary(r.getReportId(), r.getTargetType().name(), r.getTargetId(), r.getReason(), r.getReportStatus().name(), r.getCreatedAt()))
                .collect(Collectors.toList());

        // 6. Received Reports (Targeting user's boards or comments)
        List<Long> myBoardIds = boardRepository.findAllByMember(member).stream().map(Board::getBoardId).collect(Collectors.toList());
        List<Long> myCommentIds = commentRepository.findAllByMember(member).stream().map(Comment::getCommentId).collect(Collectors.toList());

        List<AdminMemberDto.ReportSummary> receivedReports = new ArrayList<>();
        receivedReports.addAll(fetchReceivedReportsByTargetIds(ContentReport.ReportTargetType.BOARD, myBoardIds));
        receivedReports.addAll(fetchReceivedReportsByTargetIds(ContentReport.ReportTargetType.COMMENT, myCommentIds));
        
        // Sort received reports by date desc
        receivedReports.sort((a, b) -> b.getCreatedAt().compareTo(a.getCreatedAt()));

        return new AdminMemberDto.DetailResponse(info, recentBoards, recentComments, sanctions, receivedReports, madeReports);
    }

    private List<AdminMemberDto.ReportSummary> fetchReceivedReportsByTargetIds(ContentReport.ReportTargetType targetType,
                                                                                List<Long> targetIds) {
        if (targetIds == null || targetIds.isEmpty()) {
            return List.of();
        }

        List<AdminMemberDto.ReportSummary> results = new ArrayList<>();
        // Oracle IN clause(1000) limit 회피를 위해 안전한 chunk 단위로 조회한다.
        for (int start = 0; start < targetIds.size(); start += ORACLE_IN_CLAUSE_SAFE_CHUNK_SIZE) {
            int end = Math.min(start + ORACLE_IN_CLAUSE_SAFE_CHUNK_SIZE, targetIds.size());
            List<Long> partition = targetIds.subList(start, end);
            results.addAll(contentReportRepository.findByTargetTypeAndTargetIdInOrderByCreatedAtDesc(targetType, partition).stream()
                    .map(r -> new AdminMemberDto.ReportSummary(r.getReportId(), r.getTargetType().name(), r.getTargetId(), r.getReason(), r.getReportStatus().name(), r.getCreatedAt()))
                    .collect(Collectors.toList()));
        }
        return results;
    }

    @Transactional
    public LevelDto adjustMemberLevelExp(long memberId, int deltaExp, String reason, String sourceIp) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));
        levelService.grantManualAdjustment(member, deltaExp, reason, sourceIp);
        return levelService.toLevelDto(member.getLevel());
    }
}
