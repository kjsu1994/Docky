package community.queue.controller;

import community.common.web.ClientIpResolver;
import community.queue.dto.QueueResponseDto;
import community.queue.service.QueueAdmissionRateLimiter;
import community.queue.service.QueueService;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.regex.Pattern;

@RestController
@RequestMapping({"/queue", "/api/queue"})
@RequiredArgsConstructor
public class QueueController {
    private static final Pattern QUEUE_CLIENT_ID_PATTERN = Pattern.compile("^web-[A-Za-z0-9][A-Za-z0-9-]{3,75}$");

    private final QueueService queueService;
    private final ClientIpResolver clientIpResolver;
    private final QueueAdmissionRateLimiter queueAdmissionRateLimiter;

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
        if (principal != null && StringUtils.hasText(principal.getName())) {
            return principal.getName();
        }

        String headerUser = request.getHeader("X-Queue-User");
        String normalizedHeaderUser = normalizeQueueUser(headerUser);
        if (normalizedHeaderUser != null) {
            queueAdmissionRateLimiter.recordAnonymousClientIdAndAssertAllowed(clientIpResolver.resolve(request), normalizedHeaderUser);
            return "ANON:" + normalizedHeaderUser;
        }

        return "ANON:" + clientIpResolver.resolve(request);
    }

    private String normalizeQueueUser(String headerUser) {
        if (!StringUtils.hasText(headerUser)) {
            return null;
        }
        String normalized = headerUser.trim();
        if (!QUEUE_CLIENT_ID_PATTERN.matcher(normalized).matches()) {
            return null;
        }
        return normalized;
    }
}
