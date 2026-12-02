package community.game.nothanks.controller;

import community.game.nothanks.dto.NoThanksGameWsDto;
import community.game.nothanks.dto.NoThanksRoomDto;
import community.game.nothanks.service.NoThanksGameService;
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
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.Positive;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/game/no-thanks")
@Validated
public class NoThanksRoomController {
    private final NoThanksGameService noThanksGameService;

    @PostMapping("/rooms")
    public ResponseEntity<NoThanksRoomDto.RoomSummary> createRoom(@Valid @RequestBody NoThanksRoomDto.CreateRequest request) {
        return new ResponseEntity<>(noThanksGameService.createRoom(request), HttpStatus.CREATED);
    }

    @GetMapping("/rooms")
    public ResponseEntity<List<NoThanksRoomDto.RoomSummary>> listRooms() {
        return ResponseEntity.ok(noThanksGameService.listWaitingRooms());
    }

    @GetMapping("/rooms/me")
    public ResponseEntity<List<NoThanksRoomDto.RoomSummary>> listMyActiveRooms() {
        return ResponseEntity.ok(noThanksGameService.listMyActiveRooms());
    }

    @PostMapping("/rooms/{roomId}/join")
    public ResponseEntity<NoThanksRoomDto.RoomSummary> joinRoom(@Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(noThanksGameService.joinRoom(roomId));
    }

    @PostMapping("/rooms/join-by-code")
    public ResponseEntity<NoThanksRoomDto.RoomSummary> joinRoomByCode(@Valid @RequestBody NoThanksRoomDto.JoinByCodeRequest request) {
        return ResponseEntity.ok(noThanksGameService.joinRoomByCode(request));
    }

    @PostMapping("/rooms/{roomId}/leave")
    public ResponseEntity<NoThanksRoomDto.RoomSummary> leaveRoom(@Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(noThanksGameService.leaveRoom(roomId));
    }

    @PatchMapping("/rooms/{roomId}/settings")
    public ResponseEntity<NoThanksRoomDto.RoomSummary> updateSettings(@Positive @PathVariable("roomId") Long roomId,
                                                                       @Valid @RequestBody NoThanksRoomDto.UpdateSettingsRequest request) {
        return ResponseEntity.ok(noThanksGameService.updateSettings(roomId, request));
    }

    @PostMapping("/rooms/{roomId}/ready")
    public ResponseEntity<Void> toggleReady(@Positive @PathVariable("roomId") Long roomId) {
        noThanksGameService.toggleReady(roomId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/rooms/{roomId}/start")
    public ResponseEntity<Void> startGame(@Positive @PathVariable("roomId") Long roomId,
                                          @Valid @RequestBody(required = false) NoThanksRoomDto.StartRequest request) {
        noThanksGameService.startGame(roomId, request);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/rooms/{roomId}/force-finish")
    public ResponseEntity<NoThanksRoomDto.RoomSummary> forceFinish(@Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(noThanksGameService.forceFinish(roomId));
    }

    @PostMapping("/rooms/{roomId}/rematch")
    public ResponseEntity<NoThanksRoomDto.RoomSummary> rematch(@Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(noThanksGameService.rematch(roomId));
    }

    @GetMapping("/rooms/{roomId}/state")
    public ResponseEntity<NoThanksGameWsDto.StatePayload> getState(@Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(noThanksGameService.getSnapshot(roomId));
    }
}
