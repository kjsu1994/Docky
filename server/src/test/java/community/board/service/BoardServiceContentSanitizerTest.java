package community.board.service;

import community.board.entity.Board;
import community.board.repository.BoardRepository;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.service.LevelService;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class BoardServiceContentSanitizerTest {

    @Test
    void createBoardSanitizesContentBeforeSave() {
        BoardRepository boardRepository = mock(BoardRepository.class);
        MemberService memberService = mock(MemberService.class);
        LevelService levelService = mock(LevelService.class);
        BoardService boardService = new BoardService(
                boardRepository,
                memberService,
                levelService,
                mock(RankingScoreService.class)
        );

        Member member = member(1L);
        Board board = board(10L, member, "<p onclick=\"alert(1)\">본문</p><script>alert(1)</script>");
        when(boardRepository.save(any(Board.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(memberService.findMember(1L)).thenReturn(member);

        Board created = boardService.createBoard(board, Board.KindOfBoard.FREE_BOARD);

        assertThat(created.getContents()).contains("<p>본문</p>");
        assertThat(created.getContents()).doesNotContain("onclick").doesNotContain("script");
    }

    @Test
    void updateBoardSanitizesContentBeforePersisting() {
        BoardRepository boardRepository = mock(BoardRepository.class);
        MemberService memberService = mock(MemberService.class);
        BoardService boardService = new BoardService(
                boardRepository,
                memberService,
                mock(LevelService.class),
                mock(RankingScoreService.class)
        );

        Member owner = member(1L);
        Board stored = board(10L, owner, "<p>기존 본문</p>");
        when(boardRepository.findById(10L)).thenReturn(Optional.of(stored));
        when(memberService.loginMemberFindByToken()).thenReturn(owner);

        Board patch = new Board();
        patch.setBoardId(10L);
        patch.setContents("<img src=\"/api/image/view?path=boards%2F10%2Fimage.png\" onerror=\"alert(1)\"><a href=\"javascript:alert(1)\">위험 링크</a>");

        Board updated = boardService.updateBoard(patch);

        assertThat(updated.getContents()).contains("src=\"/api/image/view?path=boards%2F10%2Fimage.png\"");
        assertThat(updated.getContents()).contains(">위험 링크</a>");
        assertThat(updated.getContents()).doesNotContain("onerror").doesNotContain("javascript:");
    }

    private Member member(long memberId) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setName("작성자");
        member.setRoles(List.of("ROLE_USER"));
        Level level = new Level();
        level.setLevel(1);
        member.setLevel(level);
        return member;
    }

    private Board board(Long boardId, Member member, String contents) {
        Board board = new Board();
        board.setBoardId(boardId);
        board.setMember(member);
        board.setTitle("제목");
        board.setContents(contents);
        return board;
    }
}
