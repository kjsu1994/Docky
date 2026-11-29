package community.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.notification.service.OperationalAlertService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
public class RealtimeReplayService {
    static final int MAX_EVENTS_PER_DESTINATION = 100;
    private static final int DEFAULT_LIMIT = 50;
    private static final int MIN_LIMIT = 1;
    private static final long EVENT_TTL_HOURS = 2L;
    private static final int REPLAY_KEY_CACHE_MAX_SIZE = 2048;
    private static final String REPLAY_KEY_PREFIX = "stomp:replay:";
    private static final ConcurrentHashMap<String, String> REPLAY_KEY_CACHE = new ConcurrentHashMap<>();
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private final OperationalAlertService operationalAlertService;
    private final RealtimeOperationsService realtimeOperationsService;

    public RealtimeReplayService(RedisTemplate<String, Object> redisTemplate,
                                 ObjectMapper objectMapper) {
        this(redisTemplate, objectMapper, null, null);
    }

    public RealtimeReplayService(RedisTemplate<String, Object> redisTemplate,
                                 ObjectMapper objectMapper,
                                 OperationalAlertService operationalAlertService) {
        this(redisTemplate, objectMapper, operationalAlertService, null);
    }

    @Autowired
    public RealtimeReplayService(RedisTemplate<String, Object> redisTemplate,
                                 ObjectMapper objectMapper,
                                 OperationalAlertService operationalAlertService,
                                 RealtimeOperationsService realtimeOperationsService) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.operationalAlertService = operationalAlertService;
        this.realtimeOperationsService = realtimeOperationsService;
    }

    public void record(RealtimeFanoutMessage message) {
        if (message == null) {
            return;
        }
        String destination = RealtimeDestinationPatterns.normalizeSupportedSubscription(message.getDestination());
        if (!StringUtils.hasText(destination)) {
            return;
        }
        try {
            String key = replayKey(destination);
            RealtimeFanoutMessage recordMessage = normalizedMessage(message, destination);
            boolean[] pipelined = {false};
            // RPUSH + LTRIM + EXPIRE를 단일 파이프라인 왕복(1 RTT)으로 묶어 팬아웃 지연을 줄인다.
            redisTemplate.executePipelined(new SessionCallback<Object>() {
                @Override
                @SuppressWarnings({"unchecked", "rawtypes"})
                public Object execute(RedisOperations operations) {
                    pipelined[0] = true;
                    operations.opsForList().rightPush(key, recordMessage);
                    operations.opsForList().trim(key, -MAX_EVENTS_PER_DESTINATION, -1);
                    operations.expire(key, EVENT_TTL_HOURS, TimeUnit.HOURS);
                    return null;
                }
            });
            if (!pipelined[0]) {
                redisTemplate.opsForList().rightPush(key, recordMessage);
                redisTemplate.opsForList().trim(key, -MAX_EVENTS_PER_DESTINATION, -1);
                redisTemplate.expire(key, EVENT_TTL_HOURS, TimeUnit.HOURS);
            }
            if (realtimeOperationsService != null) {
                realtimeOperationsService.recordReplayRecordSuccess(destination);
            }
        } catch (RuntimeException ex) {
            log.warn("Realtime replay record failed. destination={}, errorType={}",
                    destination,
                    ex.getClass().getSimpleName(),
                    ex);
            if (realtimeOperationsService != null) {
                realtimeOperationsService.recordReplayRecordFailure(destination, ex);
            }
            if (operationalAlertService != null) {
                operationalAlertService.notifyRealtimeFanoutFailure("replay-record", destination, ex);
            }
        }
    }

    public RealtimeReplayDto.Response recent(String destination, Integer limit, String afterMessageId) {
        String normalizedDestination = RealtimeDestinationPatterns.normalizeSupportedSubscription(destination);
        if (!StringUtils.hasText(normalizedDestination)) {
            throw new IllegalArgumentException("Realtime replay destination is not supported.");
        }
        int safeLimit = safeLimit(limit);
        List<RealtimeFanoutMessage> messages = loadRecent(normalizedDestination, safeLimit);
        FilterResult filterResult = filterAfter(messages, afterMessageId);
        if (filterResult.isFullSyncRequired() && realtimeOperationsService != null) {
            realtimeOperationsService.recordReplayFullSyncRequired(normalizedDestination);
        }
        List<RealtimeReplayDto.Event> events = filterResult.getMessages().stream()
                .map(this::toEvent)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
        return RealtimeReplayDto.Response.builder()
                .destination(normalizedDestination)
                .limit(safeLimit)
                .afterMessageId(StringUtils.hasText(afterMessageId) ? afterMessageId : null)
                .afterMessageIdFound(filterResult.getAfterMessageIdFound())
                .fullSyncRequired(filterResult.isFullSyncRequired())
                .replayedAt(OffsetDateTime.now(KST).format(TIME_FORMATTER))
                .returnedCount(events.size())
                .events(events)
                .build();
    }

    private RealtimeFanoutMessage normalizedMessage(RealtimeFanoutMessage message, String destination) {
        if (destination.equals(message.getDestination())) {
            return message;
        }
        return new RealtimeFanoutMessage(
                destination,
                message.getPayloadJson(),
                message.getMessageId(),
                message.getPublishedAt(),
                message.getPublisherId()
        );
    }

    private List<RealtimeFanoutMessage> loadRecent(String destination, int limit) {
        List<Object> values;
        try {
            values = redisTemplate.opsForList().range(replayKey(destination), -limit, -1);
            if (realtimeOperationsService != null) {
                realtimeOperationsService.recordReplayReadSuccess(destination);
            }
        } catch (RuntimeException ex) {
            log.warn("Realtime replay read failed. destination={}, errorType={}",
                    destination,
                    ex.getClass().getSimpleName(),
                    ex);
            if (realtimeOperationsService != null) {
                realtimeOperationsService.recordReplayReadFailure(destination, ex);
            }
            if (operationalAlertService != null) {
                operationalAlertService.notifyRealtimeFanoutFailure("replay-read", destination, ex);
            }
            return List.of();
        }
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<RealtimeFanoutMessage> messages = new ArrayList<>();
        for (Object value : values) {
            RealtimeFanoutMessage message = toMessage(value);
            if (message != null && destination.equals(message.getDestination())) {
                messages.add(message);
            }
        }
        return messages;
    }

    private FilterResult filterAfter(List<RealtimeFanoutMessage> messages, String afterMessageId) {
        if (!StringUtils.hasText(afterMessageId)) {
            return new FilterResult(messages, null, false);
        }
        if (messages.isEmpty()) {
            return new FilterResult(List.of(), false, true);
        }
        for (int i = 0; i < messages.size(); i++) {
            if (afterMessageId.equals(messages.get(i).getMessageId())) {
                return new FilterResult(messages.subList(i + 1, messages.size()), true, false);
            }
        }
        return new FilterResult(List.of(), false, true);
    }

    private RealtimeReplayDto.Event toEvent(RealtimeFanoutMessage message) {
        return RealtimeReplayDto.Event.builder()
                .messageId(message.getMessageId())
                .publishedAt(message.getPublishedAt())
                .publisherId(message.getPublisherId())
                .payload(readPayload(message.getPayloadJson()))
                .build();
    }

    private Object readPayload(String payloadJson) {
        if (!StringUtils.hasText(payloadJson)) {
            return null;
        }
        try {
            return objectMapper.readValue(payloadJson, Object.class);
        } catch (JsonProcessingException ex) {
            log.warn("Realtime replay payload parse failed. errorType={}", ex.getClass().getSimpleName());
            return payloadJson;
        }
    }

    private RealtimeFanoutMessage toMessage(Object value) {
        if (value instanceof RealtimeFanoutMessage) {
            return (RealtimeFanoutMessage) value;
        }
        try {
            return objectMapper.convertValue(value, RealtimeFanoutMessage.class);
        } catch (IllegalArgumentException ex) {
            log.warn("Realtime replay message conversion failed. errorType={}", ex.getClass().getSimpleName());
            return null;
        }
    }

    private int safeLimit(Integer limit) {
        if (limit == null) {
            return DEFAULT_LIMIT;
        }
        return Math.max(MIN_LIMIT, Math.min(MAX_EVENTS_PER_DESTINATION, limit));
    }

    static String replayKey(String destination) {
        String cached = REPLAY_KEY_CACHE.get(destination);
        if (cached != null) {
            return cached;
        }
        String computed = computeReplayKey(destination);
        if (REPLAY_KEY_CACHE.size() >= REPLAY_KEY_CACHE_MAX_SIZE) {
            REPLAY_KEY_CACHE.clear();
        }
        REPLAY_KEY_CACHE.put(destination, computed);
        return computed;
    }

    private static String computeReplayKey(String destination) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(destination.getBytes(StandardCharsets.UTF_8));
            return REPLAY_KEY_PREFIX + toHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required for realtime replay keys.", ex);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            result.append(Character.forDigit((value >> 4) & 0xF, 16));
            result.append(Character.forDigit(value & 0xF, 16));
        }
        return result.toString();
    }

    private static class FilterResult {
        private final List<RealtimeFanoutMessage> messages;
        private final Boolean afterMessageIdFound;
        private final boolean fullSyncRequired;

        private FilterResult(List<RealtimeFanoutMessage> messages,
                             Boolean afterMessageIdFound,
                             boolean fullSyncRequired) {
            this.messages = messages;
            this.afterMessageIdFound = afterMessageIdFound;
            this.fullSyncRequired = fullSyncRequired;
        }

        private List<RealtimeFanoutMessage> getMessages() {
            return messages;
        }

        private Boolean getAfterMessageIdFound() {
            return afterMessageIdFound;
        }

        private boolean isFullSyncRequired() {
            return fullSyncRequired;
        }
    }
}
