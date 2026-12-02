package community.admin.report.repository;

import community.admin.report.entity.ContentReport;
import community.board.entity.Board;
import community.board.repository.BoardRepository;
import community.comment.entity.Comment;
import community.comment.repository.CommentRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class ContentReportRepositoryTest {

    @Autowired
    private ContentReportRepository contentReportRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Test
    void findsReceivedReportsByContentAuthorWithoutLoadingAuthorContentIds() {
        Member author = memberRepository.save(member("author@test.com", "작성자"));
        Member reporter = memberRepository.save(member("reporter@test.com", "신고자"));
        Member other = memberRepository.save(member("other@test.com", "다른 작성자"));

        Board authorBoard = boardRepository.save(board(author, "작성자 게시글"));
        Board otherBoard = boardRepository.save(board(other, "다른 게시글"));
        Comment authorComment = commentRepository.save(comment(author, authorBoard, "작성자 댓글"));

        ContentReport boardReport = contentReportRepository.save(report(reporter, ContentReport.ReportTargetType.BOARD, authorBoard.getBoardId()));
        ContentReport commentReport = contentReportRepository.save(report(reporter, ContentReport.ReportTargetType.COMMENT, authorComment.getCommentId()));
        contentReportRepository.save(report(reporter, ContentReport.ReportTargetType.BOARD, otherBoard.getBoardId()));

        List<ContentReport> boardReports = contentReportRepository.findByTargetTypeAndBoardAuthorMemberIdOrderByCreatedAtDescReportIdDesc(
                ContentReport.ReportTargetType.BOARD,
                author.getMemberId(),
                PageRequest.of(0, 10)
        );
        List<ContentReport> commentReports = contentReportRepository.findByTargetTypeAndCommentAuthorMemberIdOrderByCreatedAtDescReportIdDesc(
                ContentReport.ReportTargetType.COMMENT,
                author.getMemberId(),
                PageRequest.of(0, 10)
        );

        assertThat(boardReports).extracting(ContentReport::getReportId).containsExactly(boardReport.getReportId());
        assertThat(commentReports).extracting(ContentReport::getReportId).containsExactly(commentReport.getReportId());
    }

    private Member member(String email, String name) {
        Member member = new Member();
        member.setEmail(email);
        member.setName(name);
        member.setPassword("encoded-password");
        member.setRoles(List.of("ROLE_USER"));
        return member;
    }

    private Board board(Member member, String title) {
        Board board = new Board();
        board.setMember(member);
        board.setKindOfBoard(Board.KindOfBoard.FREE_BOARD);
        board.setTitle(title);
        board.setContents("본문");
        board.setBoardCreator(member.getName());
        return board;
    }

    private Comment comment(Member member, Board board, String contents) {
        Comment comment = new Comment();
        comment.setMember(member);
        comment.setBoard(board);
        comment.setContents(contents);
        return comment;
    }

    private ContentReport report(Member reporter, ContentReport.ReportTargetType targetType, Long targetId) {
        ContentReport report = new ContentReport();
        report.setReporter(reporter);
        report.setTargetType(targetType);
        report.setTargetId(targetId);
        report.setReason("스팸");
        report.setReportStatus(ContentReport.ReportStatus.OPEN);
        return report;
    }
}
