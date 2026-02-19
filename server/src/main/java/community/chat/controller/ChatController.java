package community.chat.controller;

import community.chat.dto.ChatMessageDto;
import community.chat.service.ChatService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

@RequiredArgsConstructor
@Controller
public class ChatController {

    private final ChatService chatService;

    /**
     * websocket "/pub/chat/message"로 들어오는 메시징을 처리한다.
     */
    @MessageMapping("/chat/message")
    public void message(ChatMessageDto message) {
        // 메시지 서비스에서 저장 및 Redis 발행 처리
        chatService.sendAndSaveMessage(message);
    }
}
