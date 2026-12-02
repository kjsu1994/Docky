package community.comment.controller;

import community.board.service.BoardService;
import community.comment.mapper.CommentMapper;
import community.comment.service.CommentService;
import community.exception.ExceptionController;
import community.like.service.CommentLikeService;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CommentControllerValidationTest {

    @Test
    void getCommentRejectsNonPositiveIdBeforeServiceCall() throws Exception {
        Fixture fixture = fixture();

        fixture.mockMvc.perform(get("/comments/0"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fixture.commentService);
    }

    @Test
    void deleteCommentRejectsNonPositiveIdBeforeServiceCall() throws Exception {
        Fixture fixture = fixture();

        fixture.mockMvc.perform(delete("/comments/-1"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fixture.commentService);
    }

    @Test
    void likeCommentRejectsNonPositiveIdBeforeServiceCall() throws Exception {
        Fixture fixture = fixture();

        fixture.mockMvc.perform(post("/comments/0/Like"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(fixture.commentLikeService);
    }

    private Fixture fixture() {
        CommentMapper mapper = mock(CommentMapper.class);
        CommentService commentService = mock(CommentService.class);
        CommentLikeService commentLikeService = mock(CommentLikeService.class);
        MemberService memberService = mock(MemberService.class);
        BoardService boardService = mock(BoardService.class);
        Object controller = methodValidatedController(
                new CommentController(mapper, commentService, commentLikeService, memberService, boardService)
        );
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(controller)
                .setControllerAdvice(new ExceptionController())
                .build();

        return new Fixture(mockMvc, commentService, commentLikeService);
    }

    private Object methodValidatedController(CommentController controller) {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        MethodValidationPostProcessor processor = new MethodValidationPostProcessor();
        processor.setValidator(validator);
        processor.setProxyTargetClass(true);
        processor.afterPropertiesSet();
        return processor.postProcessAfterInitialization(controller, "commentController");
    }

    private static class Fixture {
        private final MockMvc mockMvc;
        private final CommentService commentService;
        private final CommentLikeService commentLikeService;

        private Fixture(MockMvc mockMvc, CommentService commentService, CommentLikeService commentLikeService) {
            this.mockMvc = mockMvc;
            this.commentService = commentService;
            this.commentLikeService = commentLikeService;
        }
    }
}
