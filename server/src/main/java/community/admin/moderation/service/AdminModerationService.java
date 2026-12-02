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
        if (ids == null || ids.isEmpty()) {
            return new AdminModerationDto.BatchUpdateHiddenResponse(0, 0, List.of());
        }
        boolean hiddenYn = Boolean.TRUE.equals(request.getHiddenYn());
        String actionType = hiddenYn ? "HIDE" : "RECOVER";
        LocalDateTime now = LocalDateTime.now();

        // 일괄 모더레이션 대상을 findAllById로 한 번에 조회하고 saveAll로 일괄 반영해 N+1을 제거한다.
        java.util.Map<Long, Board> boardsById = new java.util.HashMap<>();
        for (Board board : boardRepository.findAllById(ids)) {
            boardsById.put(board.getBoardId(), board);
        }

        List<Board> updatedBoards = new java.util.ArrayList<>();
        List<AdminModerationAction> actions = new java.util.ArrayList<>();
        List<Long> failedIds = new java.util.ArrayList<>();
        for (Long id : ids) {
            Board board = boardsById.get(id);
            if (board == null) {
                failedIds.add(id);
                continue;
            }
            board.setHiddenYn(hiddenYn);
            board.setModeratedBy(actor.getEmail());
            board.setModeratedAt(now);
            board.setModerateReason(request.getReason());
            updatedBoards.add(board);
            actions.add(buildModerationAction("BOARD", id, actionType, request.getReason(), actor));
        }

        int processedCount = updatedBoards.size();
        if (processedCount > 0) {
            boardRepository.saveAll(updatedBoards);
            adminModerationActionRepository.saveAll(actions);
            for (AdminModerationAction action : actions) {
                notifyModerationAction(action.getTargetType(), action.getTargetId(), action.getActionType());
            }
            boardService.clearBoardReadCaches();
        }
        return new AdminModerationDto.BatchUpdateHiddenResponse(ids.size(), processedCount, failedIds);
    }

    public AdminModerationDto.BatchUpdateHiddenResponse updateCommentsHidden(AdminModerationDto.BatchUpdateHiddenRequest request) {
        Member actor = findLoginMember();
        List<Long> ids = request.getIds();
        if (ids == null || ids.isEmpty()) {
            return new AdminModerationDto.BatchUpdateHiddenResponse(0, 0, List.of());
        }
        boolean hiddenYn = Boolean.TRUE.equals(request.getHiddenYn());
        String actionType = hiddenYn ? "HIDE" : "RECOVER";
        LocalDateTime now = LocalDateTime.now();

        java.util.Map<Long, Comment> commentsById = new java.util.HashMap<>();
        for (Comment comment : commentRepository.findAllById(ids)) {
            commentsById.put(comment.getCommentId(), comment);
        }

        List<Comment> updatedComments = new java.util.ArrayList<>();
        List<AdminModerationAction> actions = new java.util.ArrayList<>();
        List<Long> failedIds = new java.util.ArrayList<>();
        for (Long id : ids) {
            Comment comment = commentsById.get(id);
            if (comment == null) {
                failedIds.add(id);
                continue;
            }
            comment.setHiddenYn(hiddenYn);
            comment.setModeratedBy(actor.getEmail());
            comment.setModeratedAt(now);
            comment.setModerateReason(request.getReason());
            updatedComments.add(comment);
            actions.add(buildModerationAction("COMMENT", id, actionType, request.getReason(), actor));
        }

        int processedCount = updatedComments.size();
        if (processedCount > 0) {
            commentRepository.saveAll(updatedComments);
            adminModerationActionRepository.saveAll(actions);
            for (AdminModerationAction action : actions) {
                notifyModerationAction(action.getTargetType(), action.getTargetId(), action.getActionType());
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
        adminModerationActionRepository.save(buildModerationAction(targetType, targetId, actionType, reason, actor));
        notifyModerationAction(targetType, targetId, actionType);
    }

    private AdminModerationAction buildModerationAction(String targetType,
                                                        Long targetId,
                                                        String actionType,
                                                        String reason,
                                                        Member actor) {
        AdminModerationAction action = new AdminModerationAction();
        action.setTargetType(targetType);
        action.setTargetId(targetId);
        action.setActionType(actionType);
        action.setReason(reason);
        action.setActorMemberId(actor.getMemberId());
        action.setActorEmail(actor.getEmail());
        return action;
    }

    private void notifyModerationAction(String targetType, Long targetId, String actionType) {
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

