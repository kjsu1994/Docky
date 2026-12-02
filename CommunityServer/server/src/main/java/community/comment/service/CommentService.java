package community.comment.service;

import community.comment.entity.Comment;
import community.comment.repository.CommentRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.LevelService;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Transactional
@Service
@RequiredArgsConstructor
public class CommentService {
    private static final int DEFAULT_COMMENT_PAGE_SIZE = 20;
    private static final int MAX_COMMENT_PAGE_SIZE = 50;

    private final CommentRepository commentRepository;
    private final MemberService memberService;
    private final LevelService levelService;

    public Comment createComment(Comment comment) {
        comment.setContents(normalizeContents(comment.getContents()));
        Comment createdComment = commentRepository.save(comment);

        Member member = memberService.findMember(createdComment.getMember().getMemberId());
        member.setCommentCount(member.getCommentCount() + 1);

        boolean selfBoardComment = createdComment.getBoard() != null
                && createdComment.getBoard().getMember() != null
                && createdComment.getBoard().getMember().getMemberId() == member.getMemberId();

        // 댓글 생성 XP 반영 후 작성자 레벨을 댓글 스냅샷에 동기화/sync creator level after xp grant.
        levelService.grantCommentCreationExp(member, createdComment.getCommentId(), selfBoardComment);
        createdComment.setCreatorLevel(member.getLevel().getLevel());

        return createdComment;
    }

    public Comment updateComment(Comment comment) {
        Comment findComment = findByCommentIncludingHidden(comment.getCommentId());
        verifyCommentEditAuthority(findComment);

        Optional.ofNullable(comment.getContents())
                .map(CommentService::normalizeContents)
                .ifPresent(findComment::setContents);

        return commentRepository.save(findComment);
    }

    @Transactional(readOnly = true)
    public Comment findComment(long commentId) {
        Comment comment = findByCommentIncludingHidden(commentId);
        if (comment.isHiddenYn() || comment.getBoard() == null || comment.getBoard().isHiddenYn()) {
            throw new BusinessLogicException(ExceptionCode.COMMENT_NOT_FOUND);
        }
        return comment;
    }

    @Transactional(readOnly = true)
    public Comment findCommentIncludingHidden(long commentId) {
        return findByCommentIncludingHidden(commentId);
    }

    public Comment findVisibleCommentForUpdate(long commentId) {
        return commentRepository.findVisibleByCommentIdForUpdate(commentId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.COMMENT_NOT_FOUND));
    }

    public void deleteComment(long commentId) {
        Comment comment = findByCommentIncludingHidden(commentId);
        verifyCommentEditAuthority(comment);
        commentRepository.deleteById(commentId);
    }

    @Transactional(readOnly = true)
    public Page<Comment> findCommentsByBoard(long boardId, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size <= 0 ? DEFAULT_COMMENT_PAGE_SIZE : size), MAX_COMMENT_PAGE_SIZE);
        return commentRepository.findVisibleByBoardId(
                boardId,
                PageRequest.of(safePage - 1, safeSize, Sort.by("commentId").descending())
        );
    }

    @Transactional(readOnly = true)
    public Comment findByCommentIncludingHidden(long commentId) {
        Optional<Comment> optionalComment = commentRepository.findById(commentId);
        return optionalComment.orElseThrow(() -> new BusinessLogicException(ExceptionCode.COMMENT_NOT_FOUND));
    }

    private void verifyCommentEditAuthority(Comment comment) {
        Member loginMember = memberService.loginMemberFindByToken();

        boolean isOwner = comment.getMember() != null && comment.getMember().getMemberId() == loginMember.getMemberId();
        boolean isAdmin = loginMember.getRoles() != null &&
                loginMember.getRoles().stream().anyMatch(role ->
                        "ROLE_ADMIN".equals(role) || "ADMIN".equals(role) ||
                                "ROLE_MASTER".equals(role) || "MASTER".equals(role));

        if (!isOwner && !isAdmin) {
            throw new BusinessLogicException(ExceptionCode.COMMENT_CANNOT_CHANGE);
        }
    }

    private static String normalizeContents(String contents) {
        return contents == null ? null : contents.trim();
    }
}
