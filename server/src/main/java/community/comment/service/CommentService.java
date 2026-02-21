package community.comment.service;

import community.comment.entity.Comment;
import community.comment.repository.CommentRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import javax.transaction.Transactional;
import java.util.List;
import java.util.Optional;

@Transactional
@Service
@RequiredArgsConstructor
public class CommentService {
    private final CommentRepository commentRepository;
    private final MemberService memberService;

    public Comment createComment(Comment comment) {
        Comment createComment = commentRepository.save(comment);

        Member member = memberService.findMember(createComment.getMember().getMemberId());
        member.setCommentCount(member.getCommentCount() + 1);

        creatorLevelUpdate();

        return createComment;
    }

    public Comment updateComment(Comment comment) {
        Comment findComment = findByCommentIncludingHidden(comment.getCommentId());
        verifyCommentEditAuthority(findComment);

        Optional.ofNullable(comment.getContents())
                .ifPresent(findComment::setContents);

        return commentRepository.save(findComment);
    }

    public Comment findComment(long commentId) {
        Comment comment = findByCommentIncludingHidden(commentId);
        if (comment.isHiddenYn()) {
            throw new BusinessLogicException(ExceptionCode.COMMENT_NOT_FOUND);
        }
        return comment;
    }

    public Comment findCommentIncludingHidden(long commentId) {
        return findByCommentIncludingHidden(commentId);
    }

    public void deleteComment(long commentId) {
        Comment comment = findByCommentIncludingHidden(commentId);
        verifyCommentEditAuthority(comment);

        commentRepository.deleteById(commentId);
    }

    public Page<Comment> findCommentsByBoard(long boardId, int page, int size) {
        return commentRepository.findByBoard_BoardIdAndHiddenYnFalse(
                boardId,
                PageRequest.of(page, size, Sort.by("commentId").descending())
        );
    }

    public Comment findByCommentIncludingHidden(long commentId) {
        Optional<Comment> optionalComment = commentRepository.findById(commentId);
        return optionalComment.orElseThrow(() -> new BusinessLogicException(ExceptionCode.COMMENT_NOT_FOUND));
    }

    public void creatorLevelUpdate() {
        List<Comment> comments = commentRepository.findAll();
        for (Comment comment : comments) {
            comment.setCreatorLevel(comment.getMember().getLevel().getLevel());
        }
    }

    private void verifyCommentEditAuthority(Comment comment) {
        Member loginMember = memberService.loginMemberFindByToken();

        boolean isOwner = comment.getMember() != null &&
                comment.getMember().getMemberId() == loginMember.getMemberId();
        boolean isAdmin = loginMember.getRoles() != null &&
                loginMember.getRoles().stream()
                        .anyMatch(role ->
                                "ROLE_ADMIN".equals(role) || "ADMIN".equals(role) ||
                                        "ROLE_MASTER".equals(role) || "MASTER".equals(role));

        if (!isOwner && !isAdmin) {
            throw new BusinessLogicException(ExceptionCode.COMMENT_CANNOT_CHANGE);
        }
    }
}
