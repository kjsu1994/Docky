package community.realtime;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class RealtimeFanoutSubscriber implements MessageListener {
    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private final SimpMessageSendingOperations messagingTemplate;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            RealtimeFanoutMessage fanoutMessage = (RealtimeFanoutMessage) redisTemplate
                    .getValueSerializer()
                    .deserialize(message.getBody());
            if (fanoutMessage == null
                    || !StringUtils.hasText(fanoutMessage.getDestination())
                    || !StringUtils.hasText(fanoutMessage.getPayloadJson())) {
                return;
            }
            Object payload = objectMapper.readValue(fanoutMessage.getPayloadJson(), Object.class);
            messagingTemplate.convertAndSend(fanoutMessage.getDestination(), payload);
        } catch (Exception ex) {
            log.error("Realtime fanout receive failed. errorType={}", ex.getClass().getSimpleName(), ex);
        }
    }
}
