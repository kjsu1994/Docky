package community.board.service;

import community.board.entity.Board;
import community.board.repository.BoardRepository;
import community.member.service.LevelService;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BoardServiceRankingCacheTest {

    @Test
    void latestBoardsUsesShortCachePerKindPageAndSort() {
        BoardRepository boardRepository = mock(BoardRepository.class);
        BoardService boardService = new BoardService(
                boardRepository,
                mock(MemberService.class),
                mock(LevelService.class),
                mock(RankingScoreService.class)
        );
        Board board = board(1L, 10, 50);
        List<Board.KindOfBoard> kinds = List.of(Board.KindOfBoard.FREE_BOARD, Board.KindOfBoard.ADMIN_NOTICE);
        when(boardRepository.findByKindOfBoardInAndHiddenYnFalse(eq(kinds), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(board), PageRequest.of(0, 6), 1));

        List<Board> firstPage = boardService.findLatestBoards(kinds, PageRequest.of(0, 6)).getContent();
        List<Board> secondPage = boardService.findLatestBoards(kinds, PageRequest.of(0, 6)).getContent();

        assertThat(firstPage).containsExactly(board);
        assertThat(secondPage).containsExactly(board);
        verify(boardRepository, times(1)).findByKindOfBoardInAndHiddenYnFalse(eq(kinds), any(Pageable.class));
    }

    @Test
    void clearBoardReadCachesInvalidatesLatestCache() {
        BoardRepository boardRepository = mock(BoardRepository.class);
        BoardService boardService = new BoardService(
                boardRepository,
                mock(MemberService.class),
                mock(LevelService.class),
                mock(RankingScoreService.class)
        );
        Board board = board(1L, 10, 50);
        List<Board.KindOfBoard> kinds = List.of(Board.KindOfBoard.FREE_BOARD, Board.KindOfBoard.ADMIN_NOTICE);
        when(boardRepository.findByKindOfBoardInAndHiddenYnFalse(eq(kinds), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(board), PageRequest.of(0, 6), 1));

        boardService.findLatestBoards(kinds, PageRequest.of(0, 6));
        boardService.clearBoardReadCaches();
        boardService.findLatestBoards(kinds, PageRequest.of(0, 6));

        verify(boardRepository, times(2)).findByKindOfBoardInAndHiddenYnFalse(eq(kinds), any(Pageable.class));
    }

    @Test
    void latestBoardsCacheResetsWhenDistinctPageKeysExceedLimit() {
        BoardRepository boardRepository = mock(BoardRepository.class);
        BoardService boardService = new BoardService(
                boardRepository,
                mock(MemberService.class),
                mock(LevelService.class),
                mock(RankingScoreService.class)
        );
        Board board = board(1L, 10, 50);
        List<Board.KindOfBoard> kinds = List.of(Board.KindOfBoard.FREE_BOARD, Board.KindOfBoard.ADMIN_NOTICE);
        when(boardRepository.findByKindOfBoardInAndHiddenYnFalse(eq(kinds), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(board), PageRequest.of(0, 6), 1));

        boardService.findLatestBoards(kinds, PageRequest.of(0, 6));
        boardService.findLatestBoards(kinds, PageRequest.of(0, 6));
        for (int page = 1; page <= 101; page++) {
            boardService.findLatestBoards(kinds, PageRequest.of(page, 6));
        }
        boardService.findLatestBoards(kinds, PageRequest.of(0, 6));

        verify(boardRepository, times(103)).findByKindOfBoardInAndHiddenYnFalse(eq(kinds), any(Pageable.class));
    }

    @Test
    void rankBoardsUsesShortCachePerKind() {
        BoardRepository boardRepository = mock(BoardRepository.class);
        RankingScoreService rankingScoreService = mock(RankingScoreService.class);
        BoardService boardService = new BoardService(
                boardRepository,
                mock(MemberService.class),
                mock(LevelService.class),
                rankingScoreService
        );
        Board first = board(1L, 10, 50);
        Board second = board(2L, 3, 200);
        when(boardRepository.findAllByKindOfBoardAndHiddenYnFalse(eq(Board.KindOfBoard.FREE_BOARD), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(first, second), PageRequest.of(0, 100), 2));
        when(rankingScoreService.score(eq(first), any())).thenReturn(100.0d);
        when(rankingScoreService.score(eq(second), any())).thenReturn(50.0d);

        List<Board> firstPage = boardService.rankBoards(Board.KindOfBoard.FREE_BOARD, PageRequest.of(0, 5)).getContent();
        List<Board> secondPage = boardService.rankBoards(Board.KindOfBoard.FREE_BOARD, PageRequest.of(0, 5)).getContent();

        assertThat(firstPage).containsExactly(first, second);
        assertThat(secondPage).containsExactly(first, second);
        verify(boardRepository, times(1)).findAllByKindOfBoardAndHiddenYnFalse(eq(Board.KindOfBoard.FREE_BOARD), any(Pageable.class));
        verify(rankingScoreService, times(1)).score(eq(first), any());
        verify(rankingScoreService, times(1)).score(eq(second), any());
    }

    @Test
    void explicitClearInvalidatesRankCache() {
        BoardRepository boardRepository = mock(BoardRepository.class);
        RankingScoreService rankingScoreService = mock(RankingScoreService.class);
        BoardService boardService = new BoardService(
                boardRepository,
                mock(MemberService.class),
                mock(LevelService.class),
                rankingScoreService
        );
        Board board = board(1L, 10, 50);
        when(boardRepository.findAllByKindOfBoardAndHiddenYnFalse(eq(Board.KindOfBoard.FREE_BOARD), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(board), PageRequest.of(0, 100), 1));
        when(rankingScoreService.score(eq(board), any())).thenReturn(100.0d);

        boardService.rankBoards(Board.KindOfBoard.FREE_BOARD, PageRequest.of(0, 5));
        boardService.clearRankBoardsCache();
        boardService.rankBoards(Board.KindOfBoard.FREE_BOARD, PageRequest.of(0, 5));

        verify(boardRepository, times(2)).findAllByKindOfBoardAndHiddenYnFalse(eq(Board.KindOfBoard.FREE_BOARD), any(Pageable.class));
    }

    @Test
    void rankBoardsCacheResetsWhenDistinctCandidateKeysExceedLimit() {
        BoardRepository boardRepository = mock(BoardRepository.class);
        RankingScoreService rankingScoreService = mock(RankingScoreService.class);
        BoardService boardService = new BoardService(
                boardRepository,
                mock(MemberService.class),
                mock(LevelService.class),
                rankingScoreService
        );
        Board board = board(1L, 10, 50);
        when(boardRepository.findAllByKindOfBoardAndHiddenYnFalse(any(Board.KindOfBoard.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(board), PageRequest.of(0, 100), 1));
        when(rankingScoreService.score(eq(board), any())).thenReturn(100.0d);

        List<Pageable> requests = distinctRankCandidateRequests(51);
        for (Board.KindOfBoard kind : List.of(Board.KindOfBoard.FREE_BOARD, Board.KindOfBoard.QUESTION_ANSWER)) {
            for (Pageable request : requests) {
                boardService.rankBoards(kind, request);
            }
        }
        boardService.rankBoards(Board.KindOfBoard.FREE_BOARD, requests.get(0));

        verify(boardRepository, times(103)).findAllByKindOfBoardAndHiddenYnFalse(any(Board.KindOfBoard.class), any(Pageable.class));
    }

    @Test
    void rankBoardsFetchesBoundedCandidateWindow() {
        BoardRepository boardRepository = mock(BoardRepository.class);
        RankingScoreService rankingScoreService = mock(RankingScoreService.class);
        BoardService boardService = new BoardService(
                boardRepository,
                mock(MemberService.class),
                mock(LevelService.class),
                rankingScoreService
        );
        Board board = board(1L, 10, 50);
        when(boardRepository.findAllByKindOfBoardAndHiddenYnFalse(eq(Board.KindOfBoard.FREE_BOARD), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(board), PageRequest.of(0, 100), 125));
        when(rankingScoreService.score(eq(board), any())).thenReturn(100.0d);

        org.springframework.data.domain.Page<Board> page = boardService.rankBoards(Board.KindOfBoard.FREE_BOARD, PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(125);
        verify(boardRepository).findAllByKindOfBoardAndHiddenYnFalse(
                eq(Board.KindOfBoard.FREE_BOARD),
                org.mockito.ArgumentMatchers.argThat(pageable ->
                        pageable.getPageSize() == 100
                                && pageable.getPageNumber() == 0
                                && hasDescendingSort(pageable, "likeCount", "viewCount", "createdAt", "boardId")
                )
        );
    }

    private static boolean hasDescendingSort(Pageable pageable, String... properties) {
        List<String> actualProperties = new ArrayList<>();
        for (Sort.Order order : pageable.getSort()) {
            if (!order.getDirection().isDescending()) {
                return false;
            }
            actualProperties.add(order.getProperty());
        }
        return actualProperties.equals(List.of(properties));
    }

    private List<Pageable> distinctRankCandidateRequests(int count) {
        List<Pageable> requests = new ArrayList<>();
        Set<Integer> candidateLimits = new LinkedHashSet<>();
        for (int page = 0; page < 500 && requests.size() < count; page++) {
            for (int size = 1; size <= 20 && requests.size() < count; size++) {
                int candidateLimit = Math.min(500, Math.max(100, ((page * size) + size) * 5));
                if (candidateLimits.add(candidateLimit)) {
                    requests.add(PageRequest.of(page, size));
                }
            }
        }
        assertThat(requests).hasSize(count);
        return requests;
    }

    private Board board(Long id, int likeCount, int viewCount) {
        Board board = new Board();
        board.setBoardId(id);
        board.setKindOfBoard(Board.KindOfBoard.FREE_BOARD);
        board.setTitle("랭킹 게시글 " + id);
        board.setContents("본문");
        board.setLikeCount(likeCount);
        board.setViewCount(viewCount);
        return board;
    }
}
