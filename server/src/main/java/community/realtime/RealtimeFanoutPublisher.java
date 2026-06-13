package community.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class RealtimeFanoutPublisher {
    public static final String CHANNEL = "stomp:fanout";

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private final SimpMessageSendingOperations messagingTemplate;

    public void convertAndSend(String destination, Object payload) {
        if (!StringUtils.hasText(destination) || !destination.startsWith("/sub/")) {
            throw new IllegalArgumentException("Realtime destination must start with /sub/");
        }
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Realtime payload could not be serialized.", ex);
        }
        try {
            redisTemplate.convertAndSend(CHANNEL, new RealtimeFanoutMessage(destination, payloadJson));
        } catch (RuntimeException ex) {
            log.error("Realtime fanout publish failed. destination={}, errorType={}", destination, ex.getClass().getSimpleName(), ex);
            messagingTemplate.convertAndSend(destination, payload);
        }
    }
}
