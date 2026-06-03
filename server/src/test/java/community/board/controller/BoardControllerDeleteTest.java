package community.board.controller;

import community.board.mapper.BoardMapper;
import community.board.service.BoardService;
import community.board.service.BoardViewCountGuard;
import community.board.service.S3Service;
import community.common.web.ClientIpResolver;
import community.like.service.BoardLikeService;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

class BoardControllerDeleteTest {

    @Test
    void deleteBoardRemovesStorageObjectsBeforeBoardRow() {
        BoardService boardService = mock(BoardService.class);
        S3Service s3Service = mock(S3Service.class);
        BoardController controller = new BoardController(
                boardService,
                mock(BoardMapper.class),
                mock(BoardLikeService.class),
                s3Service,
                mock(MemberService.class),
                mock(ClientIpResolver.class),
                mock(BoardViewCountGuard.class)
        );

        ResponseEntity<?> response = controller.deleteBoard(10L);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        InOrder inOrder = inOrder(s3Service, boardService);
        inOrder.verify(s3Service).deleteBoardStorageObjects(10L);
        inOrder.verify(boardService).deleteBoard(10L);
    }
}
