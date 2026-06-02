package community.admin.moderation.service;

import community.admin.moderation.dto.AdminModerationDto;
import community.admin.moderation.entity.AdminModerationAction;
import community.admin.moderation.repository.AdminModerationActionRepository;
import community.admin.notification.service.AdminNotificationService;
import community.board.entity.Board;
import community.board.repository.BoardRepository;
import community.board.service.BoardService;
import community.comment.entity.Comment;
import community.comment.repository.CommentRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class AdminModerationService {
    private static final int PAGE_SIZE_MAX = 50;

    private final BoardRepository boardRepository;
    private final CommentRepository commentRepository;
    private final MemberRepository memberRepository;
    private final AdminModerationActionRepository adminModerationActionRepository;
    private final AdminNotificationService adminNotificationService;
    private final BoardService boardService;

    @Transactional(readOnly = true)
    public AdminModerationDto.PageResponse<AdminModerationDto.BoardItemResponse> getBoards(Boolean hiddenYn, int page, int size) {
        Pageable pageable = pageRequest(page, size);
        Page<Board> boards = hiddenYn == null
                ? boardRepository.findAllByOrderByCreatedAtDescBoardIdDesc(pageable)
                : boardRepository.findByHiddenYnOrderByCreatedAtDescBoardIdDesc(hiddenYn, pageable);

        List<AdminModerationDto.BoardItemResponse> items = boards.getContent().stream()
                .map(board -> new AdminModerationDto.BoardItemResponse(
                        board.getBoardId(),
                        board.getTitle(),
                        board.getBoardCreator(),
                        board.isHiddenYn(),
                        board.getModeratedBy(),
                        board.getModeratedAt(),
                        board.getModerateReason(),
                        board.getCreatedAt()
                ))
                .collect(Collectors.toList());
        return new AdminModerationDto.PageResponse<>(items, responsePage(pageable), pageable.getPageSize(), boards.getTotalElements(), boards.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AdminModerationDto.PageResponse<AdminModerationDto.CommentItemResponse> getComments(Boolean hiddenYn, int page, int size) {
        Pageable pageable = pageRequest(page, size);
        Page<Comment> comments = hiddenYn == null
                ? commentRepository.findAllByOrderByCreatedAtDescCommentIdDesc(pageable)
                : commentRepository.findByHiddenYnOrderByCreatedAtDescCommentIdDesc(hiddenYn, pageable);

        List<AdminModerationDto.CommentItemResponse> items = comments.getContent().stream()
                .map(comment -> new AdminModerationDto.CommentItemResponse(
                        comment.getCommentId(),
                        comment.getBoard() == null ? null : comment.getBoard().getBoardId(),
                        comment.getContents(),
                        comment.getMember() == null ? null : comment.getMember().getName(),
                        comment.isHiddenYn(),
                        comment.getModeratedBy(),
                        comment.getModeratedAt(),
                        comment.getModerateReason(),
                        comment.getCreatedAt()
                ))
                .collect(Collectors.toList());
        return new AdminModerationDto.PageResponse<>(items, responsePage(pageable), pageable.getPageSize(), comments.getTotalElements(), comments.getTotalPages());
    }

    public AdminModerationDto.BoardItemResponse updateBoardHidden(long boardId, AdminModerationDto.UpdateHiddenRequest request) {
        Member actor = findLoginMember();
        Board board = boardRepository.findById(boardId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
        board.setHiddenYn(Boolean.TRUE.equals(request.getHiddenYn()));
        board.setModeratedBy(actor.getEmail());
        board.setModeratedAt(LocalDateTime.now());
        board.setModerateReason(request.getReason());
        Board saved = boardRepository.save(board);
        boardService.clearBoardReadCaches();

        logModerationAction("BOARD", saved.getBoardId(), saved.isHiddenYn() ? "HIDE" : "RECOVER", request.getReason(), actor);
        return new AdminModerationDto.BoardItemResponse(
                saved.getBoardId(),
                saved.getTitle(),
                saved.getBoardCreator(),
                saved.isHiddenYn(),
                saved.getModeratedBy(),
                saved.getModeratedAt(),
                saved.getModerateReason(),
                saved.getCreatedAt()
        );
    }

    public AdminModerationDto.BatchUpdateHiddenResponse updateBoardsHidden(AdminModerationDto.BatchUpdateHiddenRequest request) {
        Member actor = findLoginMember();
        List<Long> ids = request.getIds();
        int processedCount = 0;
        List<Long> failedIds = new java.util.ArrayList<>();

        for (Long id : ids) {
            try {
                Board board = boardRepository.findById(id).orElse(null);
                if (board != null) {
                    board.setHiddenYn(Boolean.TRUE.equals(request.getHiddenYn()));
                    board.setModeratedBy(actor.getEmail());
                    board.setModeratedAt(LocalDateTime.now());
                    board.setModerateReason(request.getReason());
                    boardRepository.save(board);
                    logModerationAction("BOARD", id, board.isHiddenYn() ? "HIDE" : "RECOVER", request.getReason(), actor);
                    processedCount++;
                } else {
                    failedIds.add(id);
                }
            } catch (Exception e) {
                log.warn("Board batch moderation failed. boardId={}, hiddenYn={}", id, request.getHiddenYn(), e);
                failedIds.add(id);
            }
        }
        if (processedCount > 0) {
            boardService.clearBoardReadCaches();
        }
        return new AdminModerationDto.BatchUpdateHiddenResponse(ids.size(), processedCount, failedIds);
    }

    public AdminModerationDto.BatchUpdateHiddenResponse updateCommentsHidden(AdminModerationDto.BatchUpdateHiddenRequest request) {
        Member actor = findLoginMember();
        List<Long> ids = request.getIds();
        int processedCount = 0;
        List<Long> failedIds = new java.util.ArrayList<>();

        for (Long id : ids) {
            try {
                Comment comment = commentRepository.findById(id).orElse(null);
                if (comment != null) {
                    comment.setHiddenYn(Boolean.TRUE.equals(request.getHiddenYn()));
                    comment.setModeratedBy(actor.getEmail());
                    comment.setModeratedAt(LocalDateTime.now());
                    comment.setModerateReason(request.getReason());
                    commentRepository.save(comment);
                    logModerationAction("COMMENT", id, comment.isHiddenYn() ? "HIDE" : "RECOVER", request.getReason(), actor);
                    processedCount++;
                } else {
                    failedIds.add(id);
                }
            } catch (Exception e) {
                log.warn("Comment batch moderation failed. commentId={}, hiddenYn={}", id, request.getHiddenYn(), e);
                failedIds.add(id);
            }
        }
        return new AdminModerationDto.BatchUpdateHiddenResponse(ids.size(), processedCount, failedIds);
    }

    public AdminModerationDto.CommentItemResponse updateCommentHidden(long commentId, AdminModerationDto.UpdateHiddenRequest request) {
        Member actor = findLoginMember();
        Comment comment = commentRepository.findById(commentId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.COMMENT_NOT_FOUND));
        comment.setHiddenYn(Boolean.TRUE.equals(request.getHiddenYn()));
        comment.setModeratedBy(actor.getEmail());
        comment.setModeratedAt(LocalDateTime.now());
        comment.setModerateReason(request.getReason());
        Comment saved = commentRepository.save(comment);

        logModerationAction("COMMENT", saved.getCommentId(), saved.isHiddenYn() ? "HIDE" : "RECOVER", request.getReason(), actor);
        return new AdminModerationDto.CommentItemResponse(
                saved.getCommentId(),
                saved.getBoard() == null ? null : saved.getBoard().getBoardId(),
                saved.getContents(),
                saved.getMember() == null ? null : saved.getMember().getName(),
                saved.isHiddenYn(),
                saved.getModeratedBy(),
                saved.getModeratedAt(),
                saved.getModerateReason(),
                saved.getCreatedAt()
        );
    }

    private void logModerationAction(String targetType, Long targetId, String actionType, String reason, Member actor) {
        AdminModerationAction action = new AdminModerationAction();
        action.setTargetType(targetType);
        action.setTargetId(targetId);
        action.setActionType(actionType);
        action.setReason(reason);
        action.setActorMemberId(actor.getMemberId());
        action.setActorEmail(actor.getEmail());
        adminModerationActionRepository.save(action);

        adminNotificationService.createNotification(
                "MODERATION_" + actionType,
                "MEDIUM",
                "콘텐츠 모더레이션",
                targetType + " #" + targetId + " -> " + actionType,
                "/app/admin/anomalies",
                "{\"targetType\":\"" + targetType + "\",\"targetId\":" + targetId + "}"
        );
    }

    private Member findLoginMember() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return memberRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND));
    }

    private Pageable pageRequest(int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), PAGE_SIZE_MAX);
        return PageRequest.of(safePage - 1, safeSize);
    }

    private int responsePage(Pageable pageable) {
        return pageable.getPageNumber() + 1;
    }
}

