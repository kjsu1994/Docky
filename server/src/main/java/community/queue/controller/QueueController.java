package community.queue.controller;

import community.queue.dto.QueueResponseDto;
import community.queue.service.QueueService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.security.Principal;

@RestController
@RequestMapping("/api/queue")
@RequiredArgsConstructor
public class QueueController {

    private final QueueService queueService;

    @PostMapping("/join")
    public ResponseEntity<QueueResponseDto> joinQueue(Principal principal, HttpServletRequest request) {
        String userId = resolveUserId(principal, request);
        return ResponseEntity.ok(queueService.joinQueue(userId));
    }

    @GetMapping("/status")
    public ResponseEntity<QueueResponseDto> getQueueStatus(Principal principal, HttpServletRequest request) {
        String userId = resolveUserId(principal, request);
        return ResponseEntity.ok(queueService.getQueueStatus(userId));
    }

    @DeleteMapping("/leave")
    public ResponseEntity<String> leaveQueue(Principal principal, HttpServletRequest request) {
        String userId = resolveUserId(principal, request);
        queueService.leaveQueue(userId);
        return ResponseEntity.ok("정상적으로 퇴장되었습니다.");
    }

    private String resolveUserId(Principal principal, HttpServletRequest request) {
        if (principal != null && principal.getName() != null && !principal.getName().isBlank()) {
            return principal.getName();
        }

        String headerUser = request.getHeader("X-Queue-User");
        if (headerUser != null && !headerUser.isBlank()) {
            return "ANON:" + headerUser;
        }

        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return "ANON:" + forwardedFor.split(",")[0].trim();
        }

        return "ANON:" + request.getRemoteAddr();
    }
}