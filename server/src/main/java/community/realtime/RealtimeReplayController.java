package community.realtime;

import community.member.entity.Member;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.constraints.Max;
import javax.validation.constraints.Positive;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/realtime/replay")
public class RealtimeReplayController {
    private final RealtimeReplayService realtimeReplayService;
    private final RealtimeDestinationAccessService destinationAccessService;
    private final MemberService memberService;

    @GetMapping("/chat/rooms/{roomId}")
    public ResponseEntity<RealtimeReplayDto.Response> replayChatRoom(@Positive @PathVariable Long roomId,
                                                                     @RequestParam(defaultValue = "50") @Positive @Max(100) Integer limit,
                                                                     @RequestParam(name = "after_message_id", required = false) String afterMessageId) {
        Member member = memberService.loginMemberFindByToken();
        destinationAccessService.requireChatRoomAccess(roomId, member.getMemberId());
        String destination = "/sub/chat/room/%d".formatted(roomId);
        return ResponseEntity.ok(realtimeReplayService.recent(destination, limit, afterMessageId));
    }

    @GetMapping("/game/{gameCode}/rooms/{roomId}")
    public ResponseEntity<RealtimeReplayDto.Response> replayGameRoom(@PathVariable String gameCode,
                                                                     @Positive @PathVariable Long roomId,
                                                                     @RequestParam(defaultValue = "50") @Positive @Max(100) Integer limit,
                                                                     @RequestParam(name = "after_message_id", required = false) String afterMessageId) {
        Member member = memberService.loginMemberFindByToken();
        String normalizedGameCode = destinationAccessService.requireGameRoomStateAccess(gameCode, roomId, member.getMemberId());
        String destination = "/sub/game/%s/room/%d".formatted(normalizedGameCode, roomId);
        return ResponseEntity.ok(realtimeReplayService.recent(destination, limit, afterMessageId));
    }

    @GetMapping("/game/{gameCode}/rooms/{roomId}/chat")
    public ResponseEntity<RealtimeReplayDto.Response> replayGameRoomChat(@PathVariable String gameCode,
                                                                         @Positive @PathVariable Long roomId,
                                                                         @RequestParam(defaultValue = "50") @Positive @Max(100) Integer limit,
                                                                         @RequestParam(name = "after_message_id", required = false) String afterMessageId) {
        Member member = memberService.loginMemberFindByToken();
        String normalizedGameCode = destinationAccessService.requireGameRoomAccess(gameCode, roomId, member.getMemberId());
        String destination = "/sub/game/%s/room/%d/chat".formatted(normalizedGameCode, roomId);
        return ResponseEntity.ok(realtimeReplayService.recent(destination, limit, afterMessageId));
    }

    @GetMapping("/game/video/{gameCode}/rooms/{roomId}")
    public ResponseEntity<RealtimeReplayDto.Response> replayVideoGameRoom(@PathVariable String gameCode,
                                                                          @Positive @PathVariable Long roomId,
                                                                          @RequestParam(defaultValue = "50") @Positive @Max(100) Integer limit,
                                                                          @RequestParam(name = "after_message_id", required = false) String afterMessageId) {
        Member member = memberService.loginMemberFindByToken();
        String normalizedGameCode = destinationAccessService.requireVideoGameRoomAccess(gameCode, roomId, member.getMemberId());
        String destination = "/sub/game/video/%s/room/%d".formatted(normalizedGameCode, roomId);
        return ResponseEntity.ok(realtimeReplayService.recent(destination, limit, afterMessageId));
    }

    @GetMapping("/game/video/{gameCode}/rooms/{roomId}/signal")
    public ResponseEntity<RealtimeReplayDto.Response> replayVideoGameSignal(@PathVariable String gameCode,
                                                                            @Positive @PathVariable Long roomId,
                                                                            @RequestParam(defaultValue = "50") @Positive @Max(100) Integer limit,
                                                                            @RequestParam(name = "after_message_id", required = false) String afterMessageId) {
        Member member = memberService.loginMemberFindByToken();
        String normalizedGameCode = destinationAccessService.requireVideoGameRoomAccess(gameCode, roomId, member.getMemberId());
        String destination = "/sub/game/video/%s/room/%d/signal".formatted(normalizedGameCode, roomId);
        return ResponseEntity.ok(realtimeReplayService.recent(destination, limit, afterMessageId));
    }
}
