package community.board.controller;

import community.board.dto.BoardDto;
import community.board.entity.Board;
import community.board.mapper.BoardMapper;
import community.board.service.BoardService;
import community.board.service.BoardViewCountGuard;
import community.board.service.S3Service;
import community.common.web.ClientIpResolver;
import community.like.service.BoardLikeService;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BoardControllerViewCountTest {

    @Test
    void getBoardByIdIncrementsViewCountWhenGuardAcceptsRequest() throws Exception {
        Fixture fixture = fixture();
        when(fixture.clientIpResolver.resolve(fixture.request)).thenReturn("203.0.113.10");
        when(fixture.boardViewCountGuard.shouldIncreaseViewCount(10L, "203.0.113.10")).thenReturn(true);

        fixture.controller.getBoardById(10L, true, fixture.request);

        verify(fixture.boardService).updateViewCount(10L);
        verify(fixture.boardService).findBoard(10L);
    }

    @Test
    void getBoardByIdKeepsDetailResponseButSkipsDuplicateViewCount() throws Exception {
        Fixture fixture = fixture();
        when(fixture.clientIpResolver.resolve(fixture.request)).thenReturn("203.0.113.11");
        when(fixture.boardViewCountGuard.shouldIncreaseViewCount(10L, "203.0.113.11")).thenReturn(false);

        fixture.controller.getBoardById(10L, true, fixture.request);

        verify(fixture.boardService, never()).updateViewCount(10L);
        verify(fixture.boardService).findBoard(10L);
    }

    @Test
    void getBoardByIdDoesNotCallGuardWhenTrackingIsDisabled() throws Exception {
        Fixture fixture = fixture();

        fixture.controller.getBoardById(10L, false, fixture.request);

        verify(fixture.clientIpResolver, never()).resolve(fixture.request);
        verify(fixture.boardViewCountGuard, never()).shouldIncreaseViewCount(eq(10L), org.mockito.ArgumentMatchers.anyString());
        verify(fixture.boardService, never()).updateViewCount(10L);
        verify(fixture.boardService).findBoard(10L);
    }

    private Fixture fixture() throws Exception {
        BoardService boardService = mock(BoardService.class);
        BoardMapper boardMapper = mock(BoardMapper.class);
        S3Service s3Service = mock(S3Service.class);
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        BoardViewCountGuard boardViewCountGuard = mock(BoardViewCountGuard.class);
        BoardController controller = new BoardController(
                boardService,
                boardMapper,
                mock(BoardLikeService.class),
                s3Service,
                mock(MemberService.class),
                clientIpResolver,
                boardViewCountGuard
        );

        Board board = new Board();
        board.setBoardId(10L);
        when(boardService.findBoard(10L)).thenReturn(board);
        when(s3Service.uploadFiles(null, board)).thenReturn(List.of());
        when(boardMapper.uploadFilesToUploadDtoList(List.of())).thenReturn(List.of());
        when(boardMapper.boardToBoardDetailPageResponse(board, List.of())).thenReturn(new BoardDto.DetailPageResponse());

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/boards/10");
        return new Fixture(controller, boardService, clientIpResolver, boardViewCountGuard, request);
    }

    private static class Fixture {
        private final BoardController controller;
        private final BoardService boardService;
        private final ClientIpResolver clientIpResolver;
        private final BoardViewCountGuard boardViewCountGuard;
        private final MockHttpServletRequest request;

        private Fixture(BoardController controller,
                        BoardService boardService,
                        ClientIpResolver clientIpResolver,
                        BoardViewCountGuard boardViewCountGuard,
                        MockHttpServletRequest request) {
            this.controller = controller;
            this.boardService = boardService;
            this.clientIpResolver = clientIpResolver;
            this.boardViewCountGuard = boardViewCountGuard;
            this.request = request;
        }
    }
}
