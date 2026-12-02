package community.admin.moderation.controller;

import community.admin.moderation.dto.AdminModerationDto;
import community.admin.moderation.service.AdminModerationService;
import community.common.dto.SingleResponseDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Positive;

@RestController
@RequestMapping("/admin/moderation")
@RequiredArgsConstructor
@Validated
public class AdminModerationController {

    private final AdminModerationService adminModerationService;

    @GetMapping("/boards")
    public ResponseEntity<?> getBoards(@RequestParam(required = false) Boolean hiddenYn,
                                       @RequestParam(defaultValue = "1") @Min(1) int page,
                                       @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        AdminModerationDto.PageResponse<AdminModerationDto.BoardItemResponse> response =
                adminModerationService.getBoards(hiddenYn, page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PatchMapping("/boards/{board-id}")
    public ResponseEntity<?> patchBoardHidden(@PathVariable("board-id") @Positive long boardId,
                                              @Valid @RequestBody AdminModerationDto.UpdateHiddenRequest request) {
        AdminModerationDto.BoardItemResponse response = adminModerationService.updateBoardHidden(boardId, request);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PatchMapping("/boards/batch")
    public ResponseEntity<?> patchBoardsHidden(@Valid @RequestBody AdminModerationDto.BatchUpdateHiddenRequest request) {
        AdminModerationDto.BatchUpdateHiddenResponse response = adminModerationService.updateBoardsHidden(request);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/comments")
    public ResponseEntity<?> getComments(@RequestParam(required = false) Boolean hiddenYn,
                                         @RequestParam(defaultValue = "1") @Min(1) int page,
                                         @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        AdminModerationDto.PageResponse<AdminModerationDto.CommentItemResponse> response =
                adminModerationService.getComments(hiddenYn, page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PatchMapping("/comments/{comment-id}")
    public ResponseEntity<?> patchCommentHidden(@PathVariable("comment-id") @Positive long commentId,
                                                @Valid @RequestBody AdminModerationDto.UpdateHiddenRequest request) {
        AdminModerationDto.CommentItemResponse response = adminModerationService.updateCommentHidden(commentId, request);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PatchMapping("/comments/batch")
    public ResponseEntity<?> patchCommentsHidden(@Valid @RequestBody AdminModerationDto.BatchUpdateHiddenRequest request) {
        AdminModerationDto.BatchUpdateHiddenResponse response = adminModerationService.updateCommentsHidden(request);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }
}
