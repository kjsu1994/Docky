package community.chat.controller;

import community.chat.dto.ChatMessageDto;
import community.chat.service.ChatService;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Slf4j
@RequiredArgsConstructor
@Controller
public class ChatController {

    private final ChatService chatService;

    /**
     * WebSocket "/pub/chat/message"로 들어오는 메시지를 처리한다.
     */
    @MessageMapping("/chat/message")
    public void message(ChatMessageDto message, Principal principal) {
        if (principal == null) {
            throw new BusinessLogicException(ExceptionCode.NOT_LOGIN);
        }
        if (log.isDebugEnabled()) {
            log.debug(
                    "Chat message received. room={}, type={}",
                    message == null ? null : message.getRoomId(),
                    message == null ? null : message.getType()
            );
        }
        chatService.sendAndSaveMessage(message, principal.getName());
    }
}
