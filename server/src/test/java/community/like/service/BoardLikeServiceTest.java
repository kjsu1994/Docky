package community.like.service;

import community.board.entity.Board;
import community.board.service.BoardService;
import community.like.entity.BoardLike;
import community.like.repository.BoardLikeRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.member.service.LevelService;
import community.member.service.MemberService;
import community.stats.service.AnomalyDetectionService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BoardLikeServiceTest {

    @Test
    void boardLikeUsesLockedVisibleBoardAndIncrementsCount() {
        BoardLikeRepository boardLikeRepository = mock(BoardLikeRepository.class);
        BoardService boardService = mock(BoardService.class);
        MemberService memberService = mock(MemberService.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        AnomalyDetectionService anomalyDetectionService = mock(AnomalyDetectionService.class);
        BoardLikeService service = new BoardLikeService(
                boardLikeRepository,
                boardService,
                memberService,
                memberRepository,
                anomalyDetectionService,
                mock(LevelService.class)
        );
        Member actor = member(1L, 0);
        Member author = member(2L, 100);
        Board board = board(10L, author, 3);
        when(memberService.loginMemberFindByToken()).thenReturn(actor);
        when(anomalyDetectionService.evaluate("board.like.toggle", "1", 120))
                .thenReturn(new AnomalyDetectionService.DetectionResult("board.like.toggle", "1", 1L, 0.0, false, false, false));
        when(boardService.findVisibleBoardForUpdate(10L)).thenReturn(board);
        when(memberService.findVerifiedMemberForUpdate(2L)).thenReturn(author);

        Board result = service.boardLikeUP(10L);

        assertThat(result).isSameAs(board);
        assertThat(board.getLikeCount()).isEqualTo(4);
        assertThat(author.getPoint()).isEqualTo(150);
        verify(boardService).findVisibleBoardForUpdate(10L);
        verify(memberService).findVerifiedMemberForUpdate(2L);
        verify(boardService).clearRankBoardsCache(board.getKindOfBoard());
    }

    @Test
    void boardLikeUsesLockedVisibleBoardAndDecrementsActiveLike() {
        BoardLikeRepository boardLikeRepository = mock(BoardLikeRepository.class);
        BoardService boardService = mock(BoardService.class);
        MemberService memberService = mock(MemberService.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        AnomalyDetectionService anomalyDetectionService = mock(AnomalyDetectionService.class);
        BoardLikeService service = new BoardLikeService(
                boardLikeRepository,
                boardService,
                memberService,
                memberRepository,
                anomalyDetectionService,
                mock(LevelService.class)
        );
        Member actor = member(1L, 0);
        Member author = member(2L, 100);
        Board board = board(10L, author, 3);
        BoardLike boardLike = new BoardLike();
        boardLike.setBLikeStatus(true);
        when(memberService.loginMemberFindByToken()).thenReturn(actor);
        when(anomalyDetectionService.evaluate("board.like.toggle", "1", 120))
                .thenReturn(new AnomalyDetectionService.DetectionResult("board.like.toggle", "1", 1L, 0.0, false, false, false));
        when(boardService.findVisibleBoardForUpdate(anyLong())).thenReturn(board);
        when(memberService.findVerifiedMemberForUpdate(2L)).thenReturn(author);
        when(boardLikeRepository.findByMemberAndBoard(actor, board)).thenReturn(boardLike);

        Board result = service.boardLikeUP(10L);

        assertThat(result).isSameAs(board);
        assertThat(board.getLikeCount()).isEqualTo(2);
        assertThat(author.getPoint()).isEqualTo(50);
        assertThat(boardLike.getBLikeStatus()).isFalse();
        verify(memberService).findVerifiedMemberForUpdate(2L);
    }

    private Member member(long memberId, int point) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setPoint(point);
        return member;
    }

    private Board board(long boardId, Member author, int likeCount) {
        Board board = new Board();
        board.setBoardId(boardId);
        board.setMember(author);
        board.setLikeCount(likeCount);
        return board;
    }
}
