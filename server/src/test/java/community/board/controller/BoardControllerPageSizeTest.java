package community.board.controller;

import community.board.entity.Board;
import community.board.mapper.BoardMapper;
import community.board.search.SearchType;
import community.board.service.BoardService;
import community.board.service.S3Service;
import community.like.service.BoardLikeService;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BoardControllerPageSizeTest {

    @Test
    void boardListClampsRequestedPageSize() throws Exception {
        BoardService boardService = mock(BoardService.class);
        BoardMapper boardMapper = mock(BoardMapper.class);
        BoardController controller = controller(boardService, boardMapper);
        when(boardService.findBoards(eq(Board.KindOfBoard.FREE_BOARD), eq(SearchType.ALL), eq(null), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(boardMapper.boardToBoardListResponse(List.of())).thenReturn(List.of());

        controller.searchFreeBoards(Board.KindOfBoard.FREE_BOARD, null, null, PageRequest.of(0, 1000));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(boardService).findBoards(eq(Board.KindOfBoard.FREE_BOARD), eq(SearchType.ALL), eq(null), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(50);
    }

    @Test
    void rankBoardsClampRequestedPageSize() {
        BoardService boardService = mock(BoardService.class);
        BoardMapper boardMapper = mock(BoardMapper.class);
        BoardController controller = controller(boardService, boardMapper);
        when(boardService.rankBoards(eq(Board.KindOfBoard.FREE_BOARD), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(boardMapper.boardToBoardRankListResponse(List.of())).thenReturn(List.of());

        controller.rankBoards(Board.KindOfBoard.FREE_BOARD, PageRequest.of(0, 200));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(boardService).rankBoards(eq(Board.KindOfBoard.FREE_BOARD), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(20);
    }

    @Test
    void latestBoardsClampRequestedPageSize() {
        BoardService boardService = mock(BoardService.class);
        BoardMapper boardMapper = mock(BoardMapper.class);
        BoardController controller = controller(boardService, boardMapper);
        List<Board.KindOfBoard> kinds = List.of(Board.KindOfBoard.FREE_BOARD, Board.KindOfBoard.ADMIN_NOTICE);
        when(boardService.findLatestBoards(eq(kinds), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(boardMapper.boardToBoardListResponse(List.of())).thenReturn(List.of());

        controller.latestBoards(kinds, PageRequest.of(0, 200));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(boardService).findLatestBoards(eq(kinds), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(20);
    }

    @Test
    void memberBoardsClampRequestedPageSize() {
        BoardService boardService = mock(BoardService.class);
        BoardMapper boardMapper = mock(BoardMapper.class);
        BoardController controller = controller(boardService, boardMapper);
        when(boardService.findMemberBoards(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(boardMapper.boardToBoardListResponse(List.of())).thenReturn(List.of());

        controller.memberBoards(PageRequest.of(0, 200));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(boardService).findMemberBoards(captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(50);
    }

    private BoardController controller(BoardService boardService, BoardMapper boardMapper) {
        return new BoardController(
                boardService,
                boardMapper,
                mock(BoardLikeService.class),
                mock(S3Service.class),
                mock(MemberService.class)
        );
    }
}
