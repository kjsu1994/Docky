package community.stats.repository;

import community.board.entity.Board;
import community.board.repository.BoardRepository;
import community.comment.entity.Comment;
import community.comment.repository.CommentRepository;
import community.common.projection.DailyCountProjection;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
class StatsDailyCountRepositoryTest {

    @Autowired
    private BoardRepository boardRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Test
    void dailyCreatedAtAggregatesBoardAndCommentCounts() {
        Board firstBoard = board("first");
        Board secondBoard = board("second");
        boardRepository.save(firstBoard);
        boardRepository.save(secondBoard);

        commentRepository.save(comment(firstBoard, "first comment"));
        commentRepository.save(comment(firstBoard, "second comment"));
        commentRepository.flush();
        boardRepository.flush();

        LocalDate today = LocalDate.now();
        List<DailyCountProjection> boardCounts = boardRepository.countDailyCreatedAtBetween(
                today.atStartOfDay(),
                today.plusDays(1).atStartOfDay()
        );
        List<DailyCountProjection> commentCounts = commentRepository.countDailyCreatedAtBetween(
                today.atStartOfDay(),
                today.plusDays(1).atStartOfDay()
        );

        assertThat(boardCounts).singleElement().satisfies(row -> assertThat(row.getTotalCount()).isEqualTo(2L));
        assertThat(commentCounts).singleElement().satisfies(row -> assertThat(row.getTotalCount()).isEqualTo(2L));
    }

    private Board board(String title) {
        Board board = new Board();
        board.setTitle(title);
        board.setContents("contents");
        board.setKindOfBoard(Board.KindOfBoard.FREE_BOARD);
        board.setBoardCreator("tester");
        return board;
    }

    private Comment comment(Board board, String contents) {
        Comment comment = new Comment();
        comment.setBoard(board);
        comment.setContents(contents);
        return comment;
    }
}
