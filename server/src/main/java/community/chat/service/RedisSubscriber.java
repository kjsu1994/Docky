package community.chat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.chat.dto.ChatMessageDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.stereotype.Service;

@Slf4j
@RequiredArgsConstructor
@Service
public class RedisSubscriber implements MessageListener {
    private final ObjectMapper objectMapper;
    private final RedisTemplate<String, Object> redisTemplate;
    private final SimpMessageSendingOperations messagingTemplate;

    /**
     * Redis에서 메시지가 발행(publish)되면 대기하고 있던 onMessage가 해당 메시지를 받아 처리한다.
     */
    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            // RedisTemplate의 설정된 Serializer를 사용하여 객체로 직접 역직렬화
            ChatMessageDto roomMessage = (ChatMessageDto) redisTemplate.getValueSerializer().deserialize(message.getBody());

            if (roomMessage != null) {
                if (log.isDebugEnabled()) {
                    log.debug(
                            "Redis chat message forwarded. room={}, type={}, messageLength={}, hasFile={}",
                            roomMessage.getRoomId(),
                            roomMessage.getType(),
                            roomMessage.getMessage() == null ? 0 : roomMessage.getMessage().length(),
                            roomMessage.getFileUrl() != null
                    );
                }
                // Websocket 구독자들에게 메시지 Send
                messagingTemplate.convertAndSend("/sub/chat/room/" + roomMessage.getRoomId(), roomMessage);
            }
        } catch (Exception e) {
            log.error("Redis chat message receive failed. errorType={}", e.getClass().getSimpleName(), e);
        }
    }
}
