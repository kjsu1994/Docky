package community.comment.service;

import community.board.entity.Board;
import community.comment.entity.Comment;
import community.comment.repository.CommentRepository;
import community.exception.BusinessLogicException;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.service.LevelService;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CommentServicePaginationTest {

    @Test
    void findCommentsByBoardUsesOneBasedPageContract() {
        CommentRepository commentRepository = mock(CommentRepository.class);
        CommentService commentService = service(commentRepository);
        when(commentRepository.findVisibleByBoardId(eq(7L), org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new Comment()), PageRequest.of(0, 20), 1));

        Page<Comment> result = commentService.findCommentsByBoard(7L, 1, 20);

        assertThat(result.getNumber()).isZero();
        assertThat(result.getSize()).isEqualTo(20);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(commentRepository).findVisibleByBoardId(eq(7L), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isZero();
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(20);
    }

    @Test
    void findCommentsByBoardClampsInvalidPageAndLargeSize() {
        CommentRepository commentRepository = mock(CommentRepository.class);
        CommentService commentService = service(commentRepository);
        when(commentRepository.findVisibleByBoardId(eq(7L), org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new Comment()), PageRequest.of(0, 50), 120));

        Page<Comment> result = commentService.findCommentsByBoard(7L, 0, 5000);

        assertThat(result.getSize()).isEqualTo(50);
        assertThat(result.getTotalElements()).isEqualTo(120);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(commentRepository).findVisibleByBoardId(eq(7L), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageNumber()).isZero();
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(50);
    }

    @Test
    void findCommentRejectsCommentOnHiddenBoard() {
        CommentRepository commentRepository = mock(CommentRepository.class);
        CommentService commentService = service(commentRepository);
        Board hiddenBoard = new Board();
        hiddenBoard.setBoardId(7L);
        hiddenBoard.setHiddenYn(true);
        Comment comment = new Comment();
        comment.setCommentId(10L);
        comment.setBoard(hiddenBoard);
        when(commentRepository.findById(10L)).thenReturn(Optional.of(comment));

        assertThatThrownBy(() -> commentService.findComment(10L))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("댓글을 찾을 수 없습니다.");
    }

    @Test
    void createCommentTrimsContentsBeforeSave() {
        CommentRepository commentRepository = mock(CommentRepository.class);
        MemberService memberService = mock(MemberService.class);
        LevelService levelService = mock(LevelService.class);
        CommentService commentService = new CommentService(commentRepository, memberService, levelService);
        Member member = member(5L);
        Comment comment = new Comment();
        comment.setMember(member);
        comment.setBoard(new Board());
        comment.setContents("  hello comment  ");
        when(commentRepository.save(any(Comment.class))).thenAnswer(invocation -> {
            Comment saved = invocation.getArgument(0);
            saved.setCommentId(10L);
            return saved;
        });
        when(memberService.findMember(5L)).thenReturn(member);

        Comment result = commentService.createComment(comment);

        assertThat(result.getContents()).isEqualTo("hello comment");
        ArgumentCaptor<Comment> commentCaptor = ArgumentCaptor.forClass(Comment.class);
        verify(commentRepository).save(commentCaptor.capture());
        assertThat(commentCaptor.getValue().getContents()).isEqualTo("hello comment");
    }

    @Test
    void updateCommentTrimsContentsBeforeSave() {
        CommentRepository commentRepository = mock(CommentRepository.class);
        MemberService memberService = mock(MemberService.class);
        CommentService commentService = new CommentService(commentRepository, memberService, mock(LevelService.class));
        Member owner = member(5L);
        Comment existing = new Comment();
        existing.setCommentId(10L);
        existing.setMember(owner);
        existing.setContents("old");
        when(commentRepository.findById(10L)).thenReturn(Optional.of(existing));
        when(memberService.loginMemberFindByToken()).thenReturn(owner);
        when(commentRepository.save(any(Comment.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Comment request = new Comment();
        request.setCommentId(10L);
        request.setContents("  updated comment  ");

        Comment result = commentService.updateComment(request);

        assertThat(result.getContents()).isEqualTo("updated comment");
        verify(commentRepository).save(existing);
    }

    private CommentService service(CommentRepository commentRepository) {
        return new CommentService(
                commentRepository,
                mock(MemberService.class),
                mock(LevelService.class)
        );
    }

    private Member member(long memberId) {
        Member member = new Member();
        member.setMemberId(memberId);
        Level level = new Level();
        level.setLevel(3);
        member.setLevel(level);
        return member;
    }
}
