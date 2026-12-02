package community.game.chat.controller;

import community.game.chat.dto.GameChatMessageDto;
import community.game.chat.service.GameRoomChatService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class GameRoomChatController {
    private final GameRoomChatService gameRoomChatService;

    @MessageMapping("/game/{gameCode}/room/{roomId}/chat")
    public void message(@DestinationVariable String gameCode,
                        @DestinationVariable Long roomId,
                        GameChatMessageDto message,
                        Principal principal) {
        gameRoomChatService.sendMessage(gameCode, roomId, message, principal);
    }

    @GetMapping("/game/{gameCode}/rooms/{roomId}/chat/messages")
    public ResponseEntity<List<GameChatMessageDto>> getMessages(@PathVariable String gameCode,
                                                                @PathVariable Long roomId) {
        return ResponseEntity.ok(gameRoomChatService.getMessages(gameCode, roomId));
    }
}
