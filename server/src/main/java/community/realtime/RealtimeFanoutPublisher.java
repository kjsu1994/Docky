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
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

@Slf4j
@Service
public class RealtimeFanoutPublisher {
    public static final String CHANNEL = "stomp:fanout";
    private static final Function<Object, String> NO_ID_EXTRACTOR = payload -> null;
    private static final ConcurrentHashMap<Class<?>, Function<Object, String>> MESSAGE_ID_EXTRACTORS =
            new ConcurrentHashMap<>();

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
        RealtimeFanoutMessage message = fanoutMessage(normalizedDestination, payload, payloadJson);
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

    private RealtimeFanoutMessage fanoutMessage(String destination, Object payload, String payloadJson) {
        return new RealtimeFanoutMessage(
                destination,
                payloadJson,
                resolveMessageId(payload, payloadJson),
                Instant.now().toString(),
                publisherId
        );
    }

    private String resolveMessageId(Object payload, String payloadJson) {
        // 직렬화된 JSON을 매번 readTree로 재파싱하지 않고 Map/POJO에서 먼저 식별자를 추출한다.
        if (payload instanceof Map<?, ?>) {
            String directId = extractIdFromMap((Map<?, ?>) payload);
            return StringUtils.hasText(directId) ? directId : UUID.randomUUID().toString();
        }
        if (payload != null && !(payload instanceof String)) {
            String reflectedId = extractIdFromPojo(payload);
            if (StringUtils.hasText(reflectedId)) {
                return reflectedId;
            }
        }
        if (!containsMessageIdField(payloadJson)) {
            return UUID.randomUUID().toString();
        }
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

    private String extractIdFromMap(Map<?, ?> map) {
        String eventId = mapTextValue(map, "eventId", "event_id");
        if (StringUtils.hasText(eventId)) {
            return eventId;
        }
        return mapTextValue(map, "messageId", "message_id");
    }

    private String mapTextValue(Map<?, ?> map, String camelKey, String snakeKey) {
        Object value = map.get(camelKey);
        if (value == null) {
            value = map.get(snakeKey);
        }
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value);
        return StringUtils.hasText(text) ? text : null;
    }

    private String extractIdFromPojo(Object payload) {
        Function<Object, String> extractor = MESSAGE_ID_EXTRACTORS.computeIfAbsent(
                payload.getClass(),
                RealtimeFanoutPublisher::buildPojoIdExtractor
        );
        return extractor.apply(payload);
    }

    private static Function<Object, String> buildPojoIdExtractor(Class<?> type) {
        Method eventGetter = findNoArgMethod(type, "getEventId", "getEvent_id");
        Method messageGetter = findNoArgMethod(type, "getMessageId", "getMessage_id");
        if (eventGetter == null && messageGetter == null) {
            return NO_ID_EXTRACTOR;
        }
        return instance -> {
            String eventId = invokeAsText(eventGetter, instance);
            if (StringUtils.hasText(eventId)) {
                return eventId;
            }
            return invokeAsText(messageGetter, instance);
        };
    }

    private static Method findNoArgMethod(Class<?> type, String... names) {
        for (String name : names) {
            try {
                Method method = type.getMethod(name);
                if (method.getParameterCount() == 0 && method.getReturnType() != void.class) {
                    return method;
                }
            } catch (NoSuchMethodException ignored) {
                // 후보 getter가 없으면 다음 이름을 확인한다.
            }
        }
        return null;
    }

    private static String invokeAsText(Method method, Object instance) {
        if (method == null) {
            return null;
        }
        try {
            Object value = method.invoke(instance);
            if (value == null) {
                return null;
            }
            String text = String.valueOf(value);
            return StringUtils.hasText(text) ? text : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private boolean containsMessageIdField(String payloadJson) {
        if (!StringUtils.hasText(payloadJson)) {
            return false;
        }
        return payloadJson.contains("\"eventId\"")
                || payloadJson.contains("\"event_id\"")
                || payloadJson.contains("\"messageId\"")
                || payloadJson.contains("\"message_id\"");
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
