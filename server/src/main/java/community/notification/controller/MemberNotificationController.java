package community.notification.controller;

import community.common.dto.SingleResponseDto;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.notification.dto.MemberNotificationDto;
import community.notification.service.MemberNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Positive;

@RestController
@RequestMapping("/members/notifications")
@RequiredArgsConstructor
@Validated
public class MemberNotificationController {
    private final MemberService memberService;
    private final MemberNotificationService memberNotificationService;

    @GetMapping
    public ResponseEntity<?> getNotifications(@RequestParam(required = false) Boolean readYn,
                                              @RequestParam(defaultValue = "1") @Min(1) int page,
                                              @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        Member member = memberService.loginMemberFindByToken();
        MemberNotificationDto.PageResponse response = memberNotificationService.getNotifications(member, readYn, page, size);
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @GetMapping("/unread-count")
    public ResponseEntity<?> getUnreadCount() {
        Member member = memberService.loginMemberFindByToken();
        return new ResponseEntity<>(
                new SingleResponseDto<>(new MemberNotificationDto.UnreadCountResponse(memberNotificationService.getUnreadCount(member))),
                HttpStatus.OK
        );
    }

    @PatchMapping("/{notification-id}/read")
    public ResponseEntity<?> markRead(@Positive @PathVariable("notification-id") long notificationId,
                                      @Valid @RequestBody MemberNotificationDto.MarkReadRequest request) {
        Member member = memberService.loginMemberFindByToken();
        MemberNotificationDto.Response response = memberNotificationService.markRead(member, notificationId, request.getReadYn());
        return new ResponseEntity<>(new SingleResponseDto<>(response), HttpStatus.OK);
    }

    @PostMapping("/read-all")
    public ResponseEntity<?> markAllRead() {
        Member member = memberService.loginMemberFindByToken();
        memberNotificationService.markAllRead(member);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }
}
