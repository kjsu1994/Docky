package community.admin.notification.controller;

import community.admin.notification.dto.AdminNotificationDto;
import community.admin.notification.service.AdminNotificationService;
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
@RequestMapping("/admin/notifications")
@RequiredArgsConstructor
@Validated
public class AdminNotificationController {

    private final AdminNotificationService adminNotificationService;

    @GetMapping
    public ResponseEntity<?> getNotifications(@RequestParam(required = false) Boolean readYn,
                                              @RequestParam(defaultValue = "1") @Min(1) int page,
                                              @RequestParam(defaultValue = "20") @Min(1) @Max(200) int size) {
        AdminNotificationDto.PageResponse response = adminNotificationService.getNotifications(readYn, page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PatchMapping("/{notification-id}/read")
    public ResponseEntity<?> markRead(@Positive @PathVariable("notification-id") long notificationId,
                                       @Valid @RequestBody AdminNotificationDto.MarkReadRequest request) {
        boolean readYn = request.getReadYn() == null || request.getReadYn();
        AdminNotificationDto.Response response = adminNotificationService.markRead(notificationId, readYn);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/read-all")
    public ResponseEntity<?> markAllRead() {
        adminNotificationService.markAllRead();
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }

    @GetMapping("/unread-count")
    public ResponseEntity<?> getUnreadCount() {
        long unreadCount = adminNotificationService.getUnreadCount();
        return new ResponseEntity<>(new SingleResponseDto<>(unreadCount), HttpStatus.OK);
    }
}
