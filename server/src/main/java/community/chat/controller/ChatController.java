package community.chat.controller;

import community.chat.dto.ChatMessageDto;
import community.chat.service.ChatService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

@Slf4j
@RequiredArgsConstructor
@Controller
public class ChatController {

    private final ChatService chatService;

    /**
     * websocket "/pub/chat/message"로 들어오는 메시징을 처리한다.
     */
    @MessageMapping("/chat/message")
    public void message(ChatMessageDto message) {
        log.info("채팅 메시지 수신: room={}, sender={}, msg={}", message.getRoomId(), message.getSenderId(), message.getMessage());
        chatService.sendAndSaveMessage(message);
    }
}
