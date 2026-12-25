package community.board.controller;

import community.board.entity.Board;
import community.board.mapper.BoardMapper;
import community.board.search.SearchType;
import community.board.service.BoardService;
import community.board.service.BoardViewCountGuard;
import community.board.service.S3Service;
import community.common.web.ClientIpResolver;
import community.like.service.BoardLikeService;
import community.member.service.MemberService;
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

class BoardControllerPageSizeTest {

    @Test
    void boardListClampsRequestedPageSize() throws Exception {
        BoardService boardService = mock(BoardService.class);
        BoardMapper boardMapper = mock(BoardMapper.class);
        BoardController controller = controller(boardService, boardMapper);
        when(boardService.findBoards(eq(Board.KindOfBoard.FREE_BOARD), eq(SearchType.ALL), eq(null), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(boardMapper.boardToBoardListResponse(List.of())).thenReturn(List.of());

        controller.searchFreeBoards(Board.KindOfBoard.FREE_BOARD, null, null, PageRequest.of(0, 1000, Sort.by("title").ascending()));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(boardService).findBoards(eq(Board.KindOfBoard.FREE_BOARD), eq(SearchType.ALL), eq(null), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(50);
        assertDescendingSort(captor.getValue(), "createdAt", "boardId");
    }

    @Test
    void boardListHonorsWhitelistedViewAndLikeSorts() throws Exception {
        BoardService boardService = mock(BoardService.class);
        BoardMapper boardMapper = mock(BoardMapper.class);
        BoardController controller = controller(boardService, boardMapper);
        when(boardService.findBoards(eq(Board.KindOfBoard.FREE_BOARD), eq(SearchType.ALL), eq(null), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(boardMapper.boardToBoardListResponse(List.of())).thenReturn(List.of());

        controller.searchFreeBoards(Board.KindOfBoard.FREE_BOARD, null, null, PageRequest.of(0, 10, Sort.by("viewCount").descending()));
        controller.searchFreeBoards(Board.KindOfBoard.FREE_BOARD, null, null, PageRequest.of(0, 10, Sort.by("likeCount").descending()));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(boardService, org.mockito.Mockito.times(2))
                .findBoards(eq(Board.KindOfBoard.FREE_BOARD), eq(SearchType.ALL), eq(null), captor.capture());
        assertDescendingSort(captor.getAllValues().get(0), "viewCount", "boardId");
        assertDescendingSort(captor.getAllValues().get(1), "likeCount", "boardId");
    }

    @Test
    void boardListNormalizesSearchValueBeforeRepositorySearch() throws Exception {
        BoardService boardService = mock(BoardService.class);
        BoardMapper boardMapper = mock(BoardMapper.class);
        BoardController controller = controller(boardService, boardMapper);
        when(boardService.findBoards(eq(Board.KindOfBoard.FREE_BOARD), eq(SearchType.ALL), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(boardMapper.boardToBoardListResponse(List.of())).thenReturn(List.of());

        controller.searchFreeBoards(
                Board.KindOfBoard.FREE_BOARD,
                "ALL",
                "   " + "검색어 ".repeat(40) + "   ",
                PageRequest.of(0, 10)
        );

        ArgumentCaptor<String> searchValueCaptor = ArgumentCaptor.forClass(String.class);
        verify(boardService).findBoards(eq(Board.KindOfBoard.FREE_BOARD), eq(SearchType.ALL), searchValueCaptor.capture(), any(Pageable.class));
        assertThat(searchValueCaptor.getValue()).hasSizeLessThanOrEqualTo(BoardController.BOARD_SEARCH_VALUE_MAX_LENGTH);
        assertThat(searchValueCaptor.getValue()).doesNotContain("  ");
    }

    @Test
    void rankBoardsClampRequestedPageSize() {
        BoardService boardService = mock(BoardService.class);
        BoardMapper boardMapper = mock(BoardMapper.class);
        BoardController controller = controller(boardService, boardMapper);
        when(boardService.rankBoardDtos(eq(Board.KindOfBoard.FREE_BOARD), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        controller.rankBoards(Board.KindOfBoard.FREE_BOARD, PageRequest.of(0, 200, Sort.by("title").ascending()));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(boardService).rankBoardDtos(eq(Board.KindOfBoard.FREE_BOARD), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(20);
        assertDescendingSort(captor.getValue(), "likeCount", "viewCount", "createdAt", "boardId");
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

        controller.latestBoards(kinds, PageRequest.of(0, 200, Sort.by("title").ascending()));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(boardService).findLatestBoards(eq(kinds), captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(20);
        assertDescendingSort(captor.getValue(), "createdAt", "boardId");
    }

    @Test
    void memberBoardsClampRequestedPageSize() {
        BoardService boardService = mock(BoardService.class);
        BoardMapper boardMapper = mock(BoardMapper.class);
        BoardController controller = controller(boardService, boardMapper);
        when(boardService.findMemberBoards(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(boardMapper.boardToBoardListResponse(List.of())).thenReturn(List.of());

        controller.memberBoards(PageRequest.of(0, 200, Sort.by("title").ascending()));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(boardService).findMemberBoards(captor.capture());
        assertThat(captor.getValue().getPageSize()).isEqualTo(50);
        assertDescendingSort(captor.getValue(), "createdAt", "boardId");
    }

    private BoardController controller(BoardService boardService, BoardMapper boardMapper) {
        return new BoardController(
                boardService,
                boardMapper,
                mock(BoardLikeService.class),
                mock(S3Service.class),
                mock(MemberService.class),
                mock(ClientIpResolver.class),
                mock(BoardViewCountGuard.class)
        );
    }

    private static void assertDescendingSort(Pageable pageable, String... properties) {
        assertThat(pageable.getSort())
                .extracting(Sort.Order::getProperty)
                .containsExactly(properties);
        assertThat(pageable.getSort())
                .allSatisfy(order -> assertThat(order.getDirection()).isEqualTo(Sort.Direction.DESC));
    }
}
