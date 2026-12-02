package community.game.video.controller;

import community.game.video.dto.VideoGameRoomDto;
import community.game.video.service.VideoGameRoomService;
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
@RequestMapping("/game/video")
@Validated
public class VideoGameRoomController {
    private final VideoGameRoomService videoGameRoomService;

    @GetMapping("/games")
    public ResponseEntity<List<VideoGameRoomDto.GameSummary>> listGames() {
        return ResponseEntity.ok(videoGameRoomService.listGames());
    }

    @PostMapping("/{game-code}/rooms")
    public ResponseEntity<VideoGameRoomDto.RoomSummary> createRoom(@PathVariable("game-code") String gameCode,
                                                                   @Valid @RequestBody VideoGameRoomDto.CreateRequest request) {
        return new ResponseEntity<>(videoGameRoomService.createRoom(gameCode, request), HttpStatus.CREATED);
    }

    @GetMapping("/{game-code}/rooms")
    public ResponseEntity<List<VideoGameRoomDto.RoomSummary>> listRooms(@PathVariable("game-code") String gameCode) {
        return ResponseEntity.ok(videoGameRoomService.listWaitingRooms(gameCode));
    }

    @GetMapping("/{game-code}/rooms/me")
    public ResponseEntity<List<VideoGameRoomDto.RoomSummary>> listMyActiveRooms(@PathVariable("game-code") String gameCode) {
        return ResponseEntity.ok(videoGameRoomService.listMyActiveRooms(gameCode));
    }

    @PostMapping("/{game-code}/rooms/{roomId}/join")
    public ResponseEntity<VideoGameRoomDto.RoomSummary> joinRoom(@PathVariable("game-code") String gameCode,
                                                                 @Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(videoGameRoomService.joinRoom(gameCode, roomId));
    }

    @PostMapping("/{game-code}/rooms/join-by-code")
    public ResponseEntity<VideoGameRoomDto.RoomSummary> joinRoomByCode(@PathVariable("game-code") String gameCode,
                                                                       @Valid @RequestBody VideoGameRoomDto.JoinByCodeRequest request) {
        return ResponseEntity.ok(videoGameRoomService.joinRoomByCode(gameCode, request));
    }

    @PostMapping("/{game-code}/rooms/{roomId}/leave")
    public ResponseEntity<VideoGameRoomDto.RoomSummary> leaveRoom(@PathVariable("game-code") String gameCode,
                                                                  @Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(videoGameRoomService.leaveRoom(gameCode, roomId));
    }

    @PatchMapping("/{game-code}/rooms/{roomId}/settings")
    public ResponseEntity<VideoGameRoomDto.RoomSummary> updateSettings(@PathVariable("game-code") String gameCode,
                                                                       @Positive @PathVariable("roomId") Long roomId,
                                                                       @Valid @RequestBody VideoGameRoomDto.UpdateSettingsRequest request) {
        return ResponseEntity.ok(videoGameRoomService.updateSettings(gameCode, roomId, request));
    }

    @PostMapping("/{game-code}/rooms/{roomId}/ready")
    public ResponseEntity<Void> toggleReady(@PathVariable("game-code") String gameCode,
                                            @Positive @PathVariable("roomId") Long roomId) {
        videoGameRoomService.toggleReady(gameCode, roomId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{game-code}/rooms/{roomId}/start")
    public ResponseEntity<Void> startGame(@PathVariable("game-code") String gameCode,
                                          @Positive @PathVariable("roomId") Long roomId) {
        videoGameRoomService.startGame(gameCode, roomId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{game-code}/rooms/{roomId}/force-finish")
    public ResponseEntity<VideoGameRoomDto.RoomSummary> forceFinish(@PathVariable("game-code") String gameCode,
                                                                    @Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(videoGameRoomService.forceFinish(gameCode, roomId));
    }

    @GetMapping("/{game-code}/rooms/{roomId}/state")
    public ResponseEntity<VideoGameRoomDto.StatePayload> getState(@PathVariable("game-code") String gameCode,
                                                                  @Positive @PathVariable("roomId") Long roomId) {
        return ResponseEntity.ok(videoGameRoomService.getState(gameCode, roomId));
    }
}
