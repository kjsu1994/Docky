package community.comment.controller;

import community.board.service.BoardService;
import community.comment.dto.CommentDto;
import community.comment.entity.Comment;
import community.comment.mapper.CommentMapper;
import community.comment.service.CommentService;
import community.common.dto.MultiResponseDto;
import community.common.dto.SingleResponseDto;
import community.like.service.CommentLikeService;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.Positive;
import java.util.List;

@RestController
@RequestMapping("/comments")
@RequiredArgsConstructor
@Validated
public class CommentController {
    private final CommentMapper mapper;
    private final CommentService commentService;
    private final CommentLikeService commentLikeService;
    private final MemberService memberService;
    private final BoardService boardService;

    @PostMapping
    public ResponseEntity<?> postComment(@Valid @RequestBody CommentDto.Post commentPostDto) {
        Comment postComment = mapper.commentPostDtoToComment(commentPostDto);
        postComment.setMember(memberService.loginMemberFindByToken());
        postComment.setBoard(boardService.findBoard(commentPostDto.getBoardId()));

        Comment comment = commentService.createComment(postComment);
        Comment comment1 = commentService.findComment(comment.getCommentId());
        CommentDto.InfoResponse response = mapper.commentToCommentInfoResponse(comment1);

        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.CREATED);
    }

    @PatchMapping("/{comment-id}")
    public ResponseEntity<?> patchComment(@Valid @RequestBody CommentDto.Patch commentPatchDto,
                                          @Positive @PathVariable("comment-id") long commentId) {
        commentPatchDto.setCommentId(commentId);

        Comment requestComment = mapper.commentPatchDtoToComment(commentPatchDto);
        Comment comment = commentService.updateComment(requestComment);
        CommentDto.InfoResponse response = mapper.commentToCommentInfoResponse(comment);

        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/{comment-id}")
    public ResponseEntity<?> getComment(@Positive @PathVariable("comment-id") long commentId) {
        Comment comment = commentService.findComment(commentId);
        CommentDto.InfoResponse response = mapper.commentToCommentInfoResponse(comment);

        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping
    public ResponseEntity<?> getComments(@RequestParam @Positive long boardId,
                                         @RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        Page<Comment> pageComments = commentService.findCommentsByBoard(boardId, page, size);
        List<Comment> comments = pageComments.getContent();
        List<CommentDto.InfoResponse> response = mapper.commentToCommentResponses(comments);

        return new ResponseEntity<>(new MultiResponseDto<>(response, pageComments), HttpStatus.OK);
    }

    @DeleteMapping("/{comment-id}")
    public ResponseEntity<?> deleteComment(@Positive @PathVariable("comment-id") long commentId) {
        commentService.deleteComment(commentId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{comment-id}/Like")
    public ResponseEntity<?> upLikeComment(@Positive @PathVariable("comment-id") long commentId) {
        Comment likeComment = commentLikeService.commentLikeUp(commentId);
        CommentDto.Response response = mapper.commentToCommentResponse(likeComment);

        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
