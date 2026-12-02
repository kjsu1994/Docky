package community.game.lasvegas.controller;

import community.game.lasvegas.dto.LasVegasGameWsDto;
import community.game.lasvegas.dto.LasVegasRoomDto;
import community.game.lasvegas.service.LasVegasGameService;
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
@RequestMapping("/game/las-vegas")
@Validated
public class LasVegasRoomController {
    private final LasVegasGameService lasVegasGameService;

    @PostMapping("/rooms")
    public ResponseEntity<LasVegasRoomDto.RoomSummary> createRoom(@Valid @RequestBody LasVegasRoomDto.CreateRequest request) {
        return new ResponseEntity<>(lasVegasGameService.createRoom(request), HttpStatus.CREATED);
    }

    @GetMapping("/rooms")
    public ResponseEntity<List<LasVegasRoomDto.RoomSummary>> listRooms() {
        return ResponseEntity.ok(lasVegasGameService.listWaitingRooms());
    }

    @GetMapping("/rooms/me")
    public ResponseEntity<List<LasVegasRoomDto.RoomSummary>> listMyActiveRooms() {
        return ResponseEntity.ok(lasVegasGameService.listMyActiveRooms());
    }

    @PostMapping("/rooms/{roomId}/join")
    public ResponseEntity<LasVegasRoomDto.RoomSummary> joinRoom(@Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(lasVegasGameService.joinRoom(roomId));
    }

    @PostMapping("/rooms/join-by-code")
    public ResponseEntity<LasVegasRoomDto.RoomSummary> joinRoomByCode(@Valid @RequestBody LasVegasRoomDto.JoinByCodeRequest request) {
        return ResponseEntity.ok(lasVegasGameService.joinRoomByCode(request));
    }

    @PostMapping("/rooms/{roomId}/leave")
    public ResponseEntity<LasVegasRoomDto.RoomSummary> leaveRoom(@Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(lasVegasGameService.leaveRoom(roomId));
    }

    @PatchMapping("/rooms/{roomId}/settings")
    public ResponseEntity<LasVegasRoomDto.RoomSummary> updateSettings(@Positive @PathVariable("roomId") Long roomId,
                                                                       @Valid @RequestBody LasVegasRoomDto.UpdateSettingsRequest request) {
        return ResponseEntity.ok(lasVegasGameService.updateSettings(roomId, request));
    }

    @PostMapping("/rooms/{roomId}/ready")
    public ResponseEntity<Void> toggleReady(@Positive @PathVariable("roomId") Long roomId) {
        lasVegasGameService.toggleReady(roomId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/rooms/{roomId}/start")
    public ResponseEntity<Void> startGame(@Positive @PathVariable("roomId") Long roomId,
                                          @Valid @RequestBody(required = false) LasVegasRoomDto.StartRequest request) {
        lasVegasGameService.startGame(roomId, request);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/rooms/{roomId}/force-finish")
    public ResponseEntity<LasVegasRoomDto.RoomSummary> forceFinish(@Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(lasVegasGameService.forceFinish(roomId));
    }

    @PostMapping("/rooms/{roomId}/rematch")
    public ResponseEntity<LasVegasRoomDto.RoomSummary> rematch(@Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(lasVegasGameService.rematch(roomId));
    }

    @GetMapping("/rooms/{roomId}/state")
    public ResponseEntity<LasVegasGameWsDto.StatePayload> getState(@Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(lasVegasGameService.getSnapshot(roomId));
    }
}
