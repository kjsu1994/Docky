package community.like.service;

import community.comment.entity.Comment;
import community.comment.service.CommentService;
import community.like.entity.CommentLike;
import community.like.repository.CommentLikeRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.member.service.LevelService;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CommentLikeServiceTest {

    @Test
    void commentLikeUsesLockedVisibleCommentAndIncrementsCount() {
        CommentService commentService = mock(CommentService.class);
        MemberService memberService = mock(MemberService.class);
        CommentLikeRepository commentLikeRepository = mock(CommentLikeRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        CommentLikeService service = new CommentLikeService(
                commentService,
                memberService,
                commentLikeRepository,
                memberRepository,
                mock(LevelService.class)
        );
        Member actor = member(1L, 0);
        Member author = member(2L, 100);
        Comment comment = comment(10L, author, 2);
        when(memberService.loginMemberFindByToken()).thenReturn(actor);
        when(commentService.findVisibleCommentForUpdate(10L)).thenReturn(comment);
        when(memberService.findVerifiedMemberForUpdate(2L)).thenReturn(author);

        Comment result = service.commentLikeUp(10L);

        assertThat(result).isSameAs(comment);
        assertThat(comment.getLikeCount()).isEqualTo(3);
        assertThat(author.getPoint()).isEqualTo(110);
        verify(commentService).findVisibleCommentForUpdate(10L);
        verify(memberService).findVerifiedMemberForUpdate(2L);
    }

    @Test
    void commentLikeUsesLockedVisibleCommentAndDecrementsActiveLike() {
        CommentService commentService = mock(CommentService.class);
        MemberService memberService = mock(MemberService.class);
        CommentLikeRepository commentLikeRepository = mock(CommentLikeRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        CommentLikeService service = new CommentLikeService(
                commentService,
                memberService,
                commentLikeRepository,
                memberRepository,
                mock(LevelService.class)
        );
        Member actor = member(1L, 0);
        Member author = member(2L, 100);
        Comment comment = comment(10L, author, 2);
        CommentLike commentLike = new CommentLike();
        commentLike.setCLikeStatus(true);
        when(memberService.loginMemberFindByToken()).thenReturn(actor);
        when(commentService.findVisibleCommentForUpdate(10L)).thenReturn(comment);
        when(memberService.findVerifiedMemberForUpdate(2L)).thenReturn(author);
        when(commentLikeRepository.findByMemberAndComment(actor, comment)).thenReturn(commentLike);

        Comment result = service.commentLikeUp(10L);

        assertThat(result).isSameAs(comment);
        assertThat(comment.getLikeCount()).isEqualTo(1);
        assertThat(author.getPoint()).isEqualTo(90);
        assertThat(commentLike.getCLikeStatus()).isFalse();
        verify(memberService).findVerifiedMemberForUpdate(2L);
    }

    private Member member(long memberId, int point) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setPoint(point);
        return member;
    }

    private Comment comment(long commentId, Member author, int likeCount) {
        Comment comment = new Comment();
        comment.setCommentId(commentId);
        comment.setMember(author);
        comment.setLikeCount(likeCount);
        return comment;
    }
}
