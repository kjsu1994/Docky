package community.queue.controller;

import community.queue.dto.QueueResponseDto;
import community.queue.service.QueueService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;

/**
 * 대기열 API 컨트롤러
 * (유저가 줄을 서고, 상태를 확인하는 창구)
 */
@RestController
@RequestMapping("/api/queue")
@RequiredArgsConstructor
public class QueueController {

    private final QueueService queueService;

    /**
     * 대기열 진입 (POST /api/queue/join)
     * (인증된 유저의 정보를 Principal을 통해 가져옴)
     */
    @PostMapping("/join")
    public ResponseEntity<QueueResponseDto> joinQueue(Principal principal) {
        String userId = principal.getName(); // 유저 식별자 (email 등)
        return ResponseEntity.ok(queueService.joinQueue(userId));
    }

    /**
     * 현재 내 대기 상태 확인 (GET /api/queue/status)
     */
    @GetMapping("/status")
    public ResponseEntity<QueueResponseDto> getQueueStatus(Principal principal) {
        String userId = principal.getName();
        return ResponseEntity.ok(queueService.getQueueStatus(userId));
    }

    /**
     * 명시적으로 시스템 퇴장 (DELETE /api/queue/leave)
     */
    @DeleteMapping("/leave")
    public ResponseEntity<String> leaveQueue(Principal principal) {
        String userId = principal.getName();
        queueService.leaveQueue(userId);
        return ResponseEntity.ok("정상적으로 퇴장되었습니다.");
    }
}
