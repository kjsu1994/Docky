package community.game.tabletop.controller;

import community.game.tabletop.dto.TabletopGameRoomDto;
import community.game.tabletop.service.TabletopGameRoomService;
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
@RequestMapping("/game/{game-code}")
@Validated
public class TabletopGameRoomController {
    private final TabletopGameRoomService tabletopGameRoomService;

    @GetMapping("/variants")
    public ResponseEntity<List<TabletopGameRoomDto.VariantSummary>> listVariants(@PathVariable("game-code") String gameCode) {
        return ResponseEntity.ok(tabletopGameRoomService.listVariants(gameCode));
    }

    @PostMapping("/rooms")
    public ResponseEntity<TabletopGameRoomDto.RoomSummary> createRoom(@PathVariable("game-code") String gameCode,
                                                                      @Valid @RequestBody TabletopGameRoomDto.CreateRequest request) {
        return new ResponseEntity<>(tabletopGameRoomService.createRoom(gameCode, request), HttpStatus.CREATED);
    }

    @GetMapping("/rooms")
    public ResponseEntity<List<TabletopGameRoomDto.RoomSummary>> listRooms(@PathVariable("game-code") String gameCode) {
        return ResponseEntity.ok(tabletopGameRoomService.listWaitingRooms(gameCode));
    }

    @GetMapping("/rooms/me")
    public ResponseEntity<List<TabletopGameRoomDto.RoomSummary>> listMyActiveRooms(@PathVariable("game-code") String gameCode) {
        return ResponseEntity.ok(tabletopGameRoomService.listMyActiveRooms(gameCode));
    }

    @PostMapping("/rooms/{roomId}/join")
    public ResponseEntity<TabletopGameRoomDto.RoomSummary> joinRoom(@PathVariable("game-code") String gameCode,
                                                                    @Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(tabletopGameRoomService.joinRoom(gameCode, roomId));
    }

    @PostMapping("/rooms/join-by-code")
    public ResponseEntity<TabletopGameRoomDto.RoomSummary> joinRoomByCode(@PathVariable("game-code") String gameCode,
                                                                          @Valid @RequestBody TabletopGameRoomDto.JoinByCodeRequest request) {
        return ResponseEntity.ok(tabletopGameRoomService.joinRoomByCode(gameCode, request));
    }

    @PostMapping("/rooms/{roomId}/leave")
    public ResponseEntity<TabletopGameRoomDto.RoomSummary> leaveRoom(@PathVariable("game-code") String gameCode,
                                                                     @Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(tabletopGameRoomService.leaveRoom(gameCode, roomId));
    }

    @PatchMapping("/rooms/{roomId}/settings")
    public ResponseEntity<TabletopGameRoomDto.RoomSummary> updateSettings(@PathVariable("game-code") String gameCode,
                                                                          @Positive @PathVariable("roomId") Long roomId,
                                                                          @Valid @RequestBody TabletopGameRoomDto.UpdateSettingsRequest request) {
        return ResponseEntity.ok(tabletopGameRoomService.updateSettings(gameCode, roomId, request));
    }

    @PostMapping("/rooms/{roomId}/ready")
    public ResponseEntity<Void> toggleReady(@PathVariable("game-code") String gameCode,
                                            @Positive @PathVariable("roomId") Long roomId) {
        tabletopGameRoomService.toggleReady(gameCode, roomId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/rooms/{roomId}/start")
    public ResponseEntity<Void> startGame(@PathVariable("game-code") String gameCode,
                                          @Positive @PathVariable("roomId") Long roomId,
                                          @Valid @RequestBody(required = false) TabletopGameRoomDto.StartRequest request) {
        tabletopGameRoomService.startGame(gameCode, roomId, request);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/rooms/{roomId}/force-finish")
    public ResponseEntity<TabletopGameRoomDto.RoomSummary> forceFinish(@PathVariable("game-code") String gameCode,
                                                                       @Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(tabletopGameRoomService.forceFinish(gameCode, roomId));
    }

    @PostMapping("/rooms/{roomId}/rematch")
    public ResponseEntity<TabletopGameRoomDto.RoomSummary> rematch(@PathVariable("game-code") String gameCode,
                                                                   @Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(tabletopGameRoomService.rematch(gameCode, roomId));
    }

    @PostMapping("/rooms/{roomId}/actions")
    public ResponseEntity<TabletopGameRoomDto.StatePayload> handleAction(@PathVariable("game-code") String gameCode,
                                                                         @Positive @PathVariable("roomId") Long roomId,
                                                                         @Valid @RequestBody TabletopGameRoomDto.ActionRequest request) {
        return ResponseEntity.ok(tabletopGameRoomService.handleAction(gameCode, roomId, request));
    }

    @GetMapping("/rooms/{roomId}/state")
    public ResponseEntity<TabletopGameRoomDto.StatePayload> getState(@PathVariable("game-code") String gameCode,
                                                                     @Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(tabletopGameRoomService.getState(gameCode, roomId));
    }
}
