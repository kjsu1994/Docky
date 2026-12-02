package community.admin.notification.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.common.web.RequestCorrelationFilter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class OperationalAlertService {
    private static final Duration DEFAULT_DEDUPE_TTL = Duration.ofMinutes(5);
    private static final String DEDUPE_PREFIX = "ops:alert:dedupe:";
    private static final int PATH_MAX_LENGTH = 180;
    private static final int MESSAGE_TOKEN_MAX_LENGTH = 120;

    private final AdminNotificationService adminNotificationService;
    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;

    public void notifyUnhandledException(HttpServletRequest request, Exception exception) {
        String method = request == null ? "UNKNOWN" : safeToken(request.getMethod(), 20);
        String path = request == null ? "unknown" : safePath(request.getRequestURI());
        String exceptionType = exception == null ? "Exception" : safeToken(exception.getClass().getSimpleName(), MESSAGE_TOKEN_MAX_LENGTH);
        String requestId = safeToken(MDC.get(RequestCorrelationFilter.MDC_REQUEST_ID_KEY), MESSAGE_TOKEN_MAX_LENGTH);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("method", method);
        payload.put("path", path);
        payload.put("exceptionType", exceptionType);
        payload.put("requestId", requestId);

        createDeduplicatedNotification(
                "UNHANDLED_EXCEPTION",
                "HIGH",
                "서버 오류가 발생했습니다.",
                "method=" + method + ", path=" + path + ", exception=" + exceptionType + ", requestId=" + requestId,
                "/app/admin/anomalies",
                payload,
                "unhandled:" + method + ':' + path + ':' + exceptionType,
                DEFAULT_DEDUPE_TTL
        );
    }

    public void notifyRealtimeFanoutFailure(String stage, String destination, Exception exception) {
        String safeStage = safeToken(stage, 40);
        String safeDestination = safePath(destination);
        String exceptionType = exception == null ? "Exception" : safeToken(exception.getClass().getSimpleName(), MESSAGE_TOKEN_MAX_LENGTH);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("stage", safeStage);
        payload.put("destination", safeDestination);
        payload.put("exceptionType", exceptionType);

        createDeduplicatedNotification(
                "REALTIME_FANOUT_FAILURE",
                "MEDIUM",
                "실시간 fanout 장애가 감지되었습니다.",
                "stage=" + safeStage + ", destination=" + safeDestination + ", exception=" + exceptionType,
                "/app/admin/anomalies",
                payload,
                "realtime:" + safeStage + ':' + safeDestination + ':' + exceptionType,
                DEFAULT_DEDUPE_TTL
        );
    }

    public void notifyRealtimeOperationsSummaryFailure(Integer windowMinutes, Exception exception) {
        int safeWindow = windowMinutes == null ? 0 : Math.max(0, windowMinutes);
        String exceptionType = exception == null ? "Exception" : safeToken(exception.getClass().getSimpleName(), MESSAGE_TOKEN_MAX_LENGTH);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("windowMinutes", safeWindow);
        payload.put("exceptionType", exceptionType);

        createDeduplicatedNotification(
                "REALTIME_OPERATIONS_SUMMARY_FAILURE",
                "MEDIUM",
                "Realtime operations summary unavailable.",
                "window=" + safeWindow + ", exception=" + exceptionType,
                "/app/admin",
                payload,
                "realtime-summary:" + safeWindow + ':' + exceptionType,
                DEFAULT_DEDUPE_TTL
        );
    }

    public void notifyGameRoomLockFailure(String gameCode, String stage, Exception exception) {
        String safeGameCode = safeToken(gameCode, 40);
        String safeStage = safeToken(stage, 40);
        String exceptionType = exception == null ? "Exception" : safeToken(exception.getClass().getSimpleName(), MESSAGE_TOKEN_MAX_LENGTH);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("gameCode", safeGameCode);
        payload.put("stage", safeStage);
        payload.put("exceptionType", exceptionType);

        createDeduplicatedNotification(
                "GAME_ROOM_LOCK_FAILURE",
                "MEDIUM",
                "Game room lock failure detected.",
                "game=" + safeGameCode + ", stage=" + safeStage + ", exception=" + exceptionType,
                "/app/admin/anomalies",
                payload,
                "game-room-lock:" + safeGameCode + ':' + safeStage + ':' + exceptionType,
                DEFAULT_DEDUPE_TTL
        );
    }

    public void createDeduplicatedNotification(String notificationType,
                                               String severity,
                                               String title,
                                               String message,
                                               String linkUrl,
                                               Map<String, Object> payload,
                                               String dedupeKey,
                                               Duration dedupeTtl) {
        try {
            if (!shouldCreateNotification(dedupeKey, dedupeTtl)) {
                return;
            }
            adminNotificationService.createNotification(
                    notificationType,
                    severity,
                    title,
                    message,
                    linkUrl,
                    toPayloadJson(payload)
            );
        } catch (Exception ex) {
            log.warn("Operational alert notification failed. type={}, errorType={}",
                    notificationType, ex.getClass().getSimpleName(), ex);
        }
    }

    private boolean shouldCreateNotification(String dedupeKey, Duration dedupeTtl) {
        String normalizedKey = dedupeRedisKey(dedupeKey);
        if (!StringUtils.hasText(normalizedKey)) {
            return true;
        }
        try {
            Boolean created = redisTemplate.opsForValue().setIfAbsent(
                    normalizedKey,
                    "1",
                    dedupeTtl == null ? DEFAULT_DEDUPE_TTL : dedupeTtl
            );
            return !Boolean.FALSE.equals(created);
        } catch (Exception ex) {
            log.warn("Operational alert dedupe skipped because Redis is unavailable. keyHash={}, errorType={}",
                    Integer.toHexString(normalizedKey.hashCode()), ex.getClass().getSimpleName());
            return true;
        }
    }

    private String dedupeRedisKey(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return DEDUPE_PREFIX + Integer.toHexString(value.hashCode());
    }

    private String toPayloadJson(Map<String, Object> payload) {
        if (payload == null || payload.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            log.warn("Operational alert payload serialization failed. errorType={}", ex.getClass().getSimpleName());
            return null;
        }
    }

    private String safePath(String value) {
        String token = safeToken(value, PATH_MAX_LENGTH);
        if (!StringUtils.hasText(token)) {
            return "unknown";
        }
        int queryIndex = token.indexOf('?');
        return queryIndex >= 0 ? token.substring(0, queryIndex) : token;
    }

    private String safeToken(String value, int maxLength) {
        if (!StringUtils.hasText(value)) {
            return "unknown";
        }
        String trimmed = value.trim();
        StringBuilder sanitized = new StringBuilder(Math.min(trimmed.length(), maxLength));
        for (int i = 0; i < trimmed.length() && sanitized.length() < maxLength; i++) {
            char current = trimmed.charAt(i);
            if (!Character.isISOControl(current)) {
                sanitized.append(current);
            }
        }
        return sanitized.length() == 0 ? "unknown" : sanitized.toString();
    }
}
