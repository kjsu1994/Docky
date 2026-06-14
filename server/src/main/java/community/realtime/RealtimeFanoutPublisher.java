package community.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.notification.service.OperationalAlertService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
public class RealtimeFanoutPublisher {
    public static final String CHANNEL = "stomp:fanout";

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private final SimpMessageSendingOperations messagingTemplate;
    private final OperationalAlertService operationalAlertService;
    private final RealtimeReplayService realtimeReplayService;
    private final RealtimeOperationsService realtimeOperationsService;
    private final String publisherId;

    public RealtimeFanoutPublisher(RedisTemplate<String, Object> redisTemplate,
                                   ObjectMapper objectMapper,
                                   SimpMessageSendingOperations messagingTemplate) {
        this(redisTemplate, objectMapper, messagingTemplate, null, null, null);
    }

    public RealtimeFanoutPublisher(RedisTemplate<String, Object> redisTemplate,
                                   ObjectMapper objectMapper,
                                   SimpMessageSendingOperations messagingTemplate,
                                   OperationalAlertService operationalAlertService) {
        this(redisTemplate, objectMapper, messagingTemplate, operationalAlertService, null, null);
    }

    public RealtimeFanoutPublisher(RedisTemplate<String, Object> redisTemplate,
                                   ObjectMapper objectMapper,
                                   SimpMessageSendingOperations messagingTemplate,
                                   OperationalAlertService operationalAlertService,
                                   RealtimeReplayService realtimeReplayService) {
        this(redisTemplate, objectMapper, messagingTemplate, operationalAlertService, realtimeReplayService, null);
    }

    @Autowired
    public RealtimeFanoutPublisher(RedisTemplate<String, Object> redisTemplate,
                                   ObjectMapper objectMapper,
                                   SimpMessageSendingOperations messagingTemplate,
                                   OperationalAlertService operationalAlertService,
                                   RealtimeReplayService realtimeReplayService,
                                   RealtimeOperationsService realtimeOperationsService) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.messagingTemplate = messagingTemplate;
        this.operationalAlertService = operationalAlertService;
        this.realtimeReplayService = realtimeReplayService;
        this.realtimeOperationsService = realtimeOperationsService;
        this.publisherId = ManagementFactory.getRuntimeMXBean().getName();
    }

    public void convertAndSend(String destination, Object payload) {
        String normalizedDestination = RealtimeDestinationPatterns.normalizeSupportedSubscription(destination);
        if (!StringUtils.hasText(normalizedDestination)) {
            throw new IllegalArgumentException("Realtime destination is not supported.");
        }
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Realtime payload could not be serialized.", ex);
        }
        RealtimeFanoutMessage message = fanoutMessage(normalizedDestination, payloadJson);
        if (realtimeReplayService != null) {
            realtimeReplayService.record(message);
        }
        try {
            redisTemplate.convertAndSend(CHANNEL, message);
            if (realtimeOperationsService != null) {
                realtimeOperationsService.recordPublishSuccess(normalizedDestination);
            }
        } catch (RuntimeException ex) {
            log.error("Realtime fanout publish failed. destination={}, errorType={}", normalizedDestination, ex.getClass().getSimpleName(), ex);
            if (realtimeOperationsService != null) {
                realtimeOperationsService.recordPublishFailure(normalizedDestination, ex);
            }
            if (operationalAlertService != null) {
                operationalAlertService.notifyRealtimeFanoutFailure("publish", normalizedDestination, ex);
            }
            messagingTemplate.convertAndSend(normalizedDestination, payload);
        }
    }

    private RealtimeFanoutMessage fanoutMessage(String destination, String payloadJson) {
        return new RealtimeFanoutMessage(
                destination,
                payloadJson,
                resolveMessageId(payloadJson),
                Instant.now().toString(),
                publisherId
        );
    }

    private String resolveMessageId(String payloadJson) {
        try {
            JsonNode root = objectMapper.readTree(payloadJson);
            String eventId = textValue(root, "eventId", "event_id");
            if (StringUtils.hasText(eventId)) {
                return eventId;
            }
            String messageId = textValue(root, "messageId", "message_id");
            if (StringUtils.hasText(messageId)) {
                return messageId;
            }
        } catch (JsonProcessingException ex) {
            log.debug("Realtime payload message id extraction skipped. errorType={}", ex.getClass().getSimpleName());
        }
        return UUID.randomUUID().toString();
    }

    private String textValue(JsonNode root, String camelKey, String snakeKey) {
        if (root == null || !root.isObject()) {
            return null;
        }
        JsonNode value = root.get(camelKey);
        if (value == null) {
            value = root.get(snakeKey);
        }
        return value == null || value.isNull() ? null : value.asText();
    }
}
