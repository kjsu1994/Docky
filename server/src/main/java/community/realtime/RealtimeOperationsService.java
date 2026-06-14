package community.realtime;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import community.admin.notification.service.OperationalAlertService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
public class RealtimeOperationsService {
    private static final String KEY_PREFIX = "realtime:ops:";
    private static final String LAST_FAILURE_KEY = "realtime:ops:last-failure";
    private static final int DEFAULT_WINDOW_MINUTES = 60;
    private static final int MIN_WINDOW_MINUTES = 1;
    private static final int MAX_WINDOW_MINUTES = 1440;
    private static final long METRIC_TTL_HOURS = 72L;
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter BUCKET_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final Pattern CHAT_ROOM_PATTERN = Pattern.compile("^/sub/chat/room/\\d+$");
    private static final Pattern GAME_ROOM_PATTERN = Pattern.compile("^/sub/game/([^/]+)/room/\\d+$");
    private static final Pattern GAME_CHAT_PATTERN = Pattern.compile("^/sub/game/([^/]+)/room/\\d+/chat$");
    private static final Pattern VIDEO_ROOM_PATTERN = Pattern.compile("^/sub/game/video/([^/]+)/room/\\d+$");
    private static final Pattern VIDEO_SIGNAL_PATTERN = Pattern.compile("^/sub/game/video/([^/]+)/room/\\d+/signal$");

    private final RedisTemplate<String, Object> redisTemplate;
    private final Clock clock;
    private final MeterRegistry meterRegistry;
    private final OperationalAlertService operationalAlertService;

    @Autowired
    public RealtimeOperationsService(RedisTemplate<String, Object> redisTemplate,
                                     MeterRegistry meterRegistry,
                                     OperationalAlertService operationalAlertService) {
        this(redisTemplate, Clock.system(KST), meterRegistry, operationalAlertService);
    }

    RealtimeOperationsService(RedisTemplate<String, Object> redisTemplate, Clock clock) {
        this(redisTemplate, clock, null, null);
    }

    RealtimeOperationsService(RedisTemplate<String, Object> redisTemplate,
                              Clock clock,
                              MeterRegistry meterRegistry) {
        this(redisTemplate, clock, meterRegistry, null);
    }

    RealtimeOperationsService(RedisTemplate<String, Object> redisTemplate,
                              Clock clock,
                              MeterRegistry meterRegistry,
                              OperationalAlertService operationalAlertService) {
        this.redisTemplate = redisTemplate;
        this.clock = clock;
        this.meterRegistry = meterRegistry;
        this.operationalAlertService = operationalAlertService;
    }

    public void recordPublishSuccess(String destination) {
        record("publish", "success", destination, null);
    }

    public void recordPublishFailure(String destination, Throwable error) {
        record("publish", "failure", destination, error);
    }

    public void recordReceiveSuccess(String destination) {
        record("receive", "success", destination, null);
    }

    public void recordReceiveFailure(String destination, Throwable error) {
        record("receive", "failure", destination, error);
    }

    public void recordReceiveRejected(String destination, Throwable error) {
        record("receive", "rejected", destination, error);
    }

    public void recordClientSendRejected(String destination) {
        record("client_send", "rejected", destination, null);
    }

    public void recordClientSubscribeRejected(String destination) {
        record("client_subscribe", "rejected", destination, null);
    }

    public void recordReplayRecordSuccess(String destination) {
        record("replay_record", "success", destination, null);
    }

    public void recordReplayRecordFailure(String destination, Throwable error) {
        record("replay_record", "failure", destination, error);
    }

    public void recordReplayReadSuccess(String destination) {
        record("replay_read", "success", destination, null);
    }

    public void recordReplayReadFailure(String destination, Throwable error) {
        record("replay_read", "failure", destination, error);
    }

    public void recordReplayFullSyncRequired(String destination) {
        record("replay_sync", "full_sync_required", destination, null);
    }

    public void recordRoomLockSuccess(String gameCode) {
        record("room_lock", "success", gameRoomDestination(gameCode), null);
    }

    public void recordRoomLockBusy(String gameCode) {
        record("room_lock", "busy", gameRoomDestination(gameCode), null);
    }

    public void recordRoomLockFailure(String gameCode, Throwable error) {
        record("room_lock", "failure", gameRoomDestination(gameCode), error);
    }

    public RealtimeOperationsDto.SummaryResponse summary(Integer minutes) {
        int windowMinutes = safeWindow(minutes);
        OffsetDateTime now = now();
        Map<String, CounterAccumulator> counters = new HashMap<>();
        try {
            for (int offset = 0; offset < windowMinutes; offset++) {
                Map<Object, Object> entries = redisTemplate.opsForHash().entries(bucketKey(now.minusMinutes(offset)));
                if (entries == null || entries.isEmpty()) {
                    continue;
                }
                entries.forEach((field, value) -> addCounter(counters, String.valueOf(field), toLong(value)));
            }
            List<RealtimeOperationsDto.Counter> result = counters.values().stream()
                    .map(CounterAccumulator::toResponse)
                    .sorted((left, right) -> Long.compare(right.getCount(), left.getCount()))
                    .collect(Collectors.toList());
            long total = result.stream().mapToLong(RealtimeOperationsDto.Counter::getCount).sum();
            long nonSuccessTotal = result.stream()
                    .filter(counter -> !"success".equals(counter.getOutcome()))
                    .mapToLong(RealtimeOperationsDto.Counter::getCount)
                    .sum();
            long fullSyncRequiredTotal = result.stream()
                    .filter(counter -> "replay_sync".equals(counter.getOperation())
                            && "full_sync_required".equals(counter.getOutcome()))
                    .mapToLong(RealtimeOperationsDto.Counter::getCount)
                    .sum();
            RealtimeOperationsDto.LastFailure lastFailure = lastFailure();
            recordSummaryRead("success", "none");
            return RealtimeOperationsDto.SummaryResponse.builder()
                    .minutes(windowMinutes)
                    .sampledAt(now.format(TIME_FORMATTER))
                    .redisAvailable(true)
                    .readError(null)
                    .totalEvents(total)
                    .nonSuccessEvents(nonSuccessTotal)
                    .fullSyncRequiredEvents(fullSyncRequiredTotal)
                    .counters(result)
                    .lastFailure(lastFailure)
                    .build();
        } catch (RuntimeException ex) {
            log.warn("Realtime operations summary unavailable. errorType={}", ex.getClass().getSimpleName());
            recordSummaryRead("failure", ex.getClass().getSimpleName());
            if (operationalAlertService != null) {
                operationalAlertService.notifyRealtimeOperationsSummaryFailure(windowMinutes, ex);
            }
            return RealtimeOperationsDto.SummaryResponse.builder()
                    .minutes(windowMinutes)
                    .sampledAt(now.format(TIME_FORMATTER))
                    .redisAvailable(false)
                    .readError(ex.getClass().getSimpleName())
                    .totalEvents(0L)
                    .nonSuccessEvents(0L)
                    .fullSyncRequiredEvents(0L)
                    .counters(List.of())
                    .lastFailure(null)
                    .build();
        }
    }

    private void record(String operation, String outcome, String destination, Throwable error) {
        String route = routeOf(destination);
        recordMeter(operation, outcome, route);
        try {
            String key = bucketKey(now());
            redisTemplate.opsForHash().increment(key, field(operation, outcome, route), 1L);
            redisTemplate.expire(key, METRIC_TTL_HOURS, TimeUnit.HOURS);
            if (error != null) {
                writeLastFailure(operation, route, error);
            }
        } catch (RuntimeException ex) {
            log.debug("Realtime operations metric write skipped. operation={}, outcome={}, errorType={}",
                    operation,
                    outcome,
                    ex.getClass().getSimpleName());
        }
    }

    private void recordMeter(String operation, String outcome, String route) {
        if (meterRegistry == null) {
            return;
        }
        Counter.builder("realtime.operation.events")
                .description("Realtime fanout and replay operation events")
                .tag("operation", operation)
                .tag("outcome", outcome)
                .tag("route", route)
                .register(meterRegistry)
                .increment();
    }

    private void recordSummaryRead(String outcome, String errorType) {
        if (meterRegistry == null) {
            return;
        }
        Counter.builder("realtime.operation.summary.reads")
                .description("Realtime operations summary read attempts")
                .tag("outcome", outcome)
                .tag("error_type", errorType)
                .register(meterRegistry)
                .increment();
    }

    private void writeLastFailure(String operation, String route, Throwable error) {
        Map<String, String> values = Map.of(
                "operation", operation,
                "route", route,
                "errorType", error.getClass().getSimpleName(),
                "occurredAt", now().format(TIME_FORMATTER)
        );
        redisTemplate.opsForHash().putAll(LAST_FAILURE_KEY, values);
        redisTemplate.expire(LAST_FAILURE_KEY, METRIC_TTL_HOURS, TimeUnit.HOURS);
    }

    private RealtimeOperationsDto.LastFailure lastFailure() {
        Map<Object, Object> values = redisTemplate.opsForHash().entries(LAST_FAILURE_KEY);
        if (values == null || values.isEmpty()) {
            return null;
        }
        return RealtimeOperationsDto.LastFailure.builder()
                .operation(toString(values.get("operation")))
                .route(toString(values.get("route")))
                .errorType(toString(values.get("errorType")))
                .occurredAt(toString(values.get("occurredAt")))
                .build();
    }

    private void addCounter(Map<String, CounterAccumulator> counters, String field, long count) {
        if (count <= 0L) {
            return;
        }
        String[] parts = field.split("\\|", -1);
        if (parts.length != 3) {
            return;
        }
        String key = field(parts[0], parts[1], parts[2]);
        counters.computeIfAbsent(key, ignored -> new CounterAccumulator(parts[0], parts[1], parts[2]))
                .add(count);
    }

    private String bucketKey(OffsetDateTime time) {
        return KEY_PREFIX + time.format(BUCKET_FORMATTER);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).withSecond(0).withNano(0);
    }

    private int safeWindow(Integer minutes) {
        if (minutes == null) {
            return DEFAULT_WINDOW_MINUTES;
        }
        return Math.max(MIN_WINDOW_MINUTES, Math.min(MAX_WINDOW_MINUTES, minutes));
    }

    private String field(String operation, String outcome, String route) {
        return operation + "|" + outcome + "|" + route;
    }

    private String gameRoomDestination(String gameCode) {
        return "/sub/game/" + gameCode(gameCode) + "/room/0";
    }

    private long toLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value instanceof String) {
            try {
                return Long.parseLong((String) value);
            } catch (NumberFormatException ignored) {
                return 0L;
            }
        }
        return 0L;
    }

    private String toString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    static String routeOf(String destination) {
        if (!StringUtils.hasText(destination)) {
            return "unknown";
        }
        String normalized = destination.trim();
        if (CHAT_ROOM_PATTERN.matcher(normalized).matches()) {
            return "chat.room";
        }
        Matcher videoSignal = VIDEO_SIGNAL_PATTERN.matcher(normalized);
        if (videoSignal.matches()) {
            return "game.video." + gameCode(videoSignal.group(1)) + ".signal";
        }
        Matcher videoRoom = VIDEO_ROOM_PATTERN.matcher(normalized);
        if (videoRoom.matches()) {
            return "game.video." + gameCode(videoRoom.group(1)) + ".room";
        }
        Matcher gameChat = GAME_CHAT_PATTERN.matcher(normalized);
        if (gameChat.matches()) {
            return "game." + gameCode(gameChat.group(1)) + ".chat";
        }
        Matcher gameRoom = GAME_ROOM_PATTERN.matcher(normalized);
        if (gameRoom.matches()) {
            return "game." + gameCode(gameRoom.group(1)) + ".room";
        }
        return "other";
    }

    private static String gameCode(String value) {
        String normalized = String.valueOf(value == null ? "" : value)
                .trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_-]", "");
        if (normalized.isBlank()) {
            return "unknown";
        }
        return normalized.length() > 40 ? normalized.substring(0, 40) : normalized;
    }

    private static class CounterAccumulator {
        private final String operation;
        private final String outcome;
        private final String route;
        private long count;

        private CounterAccumulator(String operation, String outcome, String route) {
            this.operation = operation;
            this.outcome = outcome;
            this.route = route;
        }

        private void add(long delta) {
            count += delta;
        }

        private RealtimeOperationsDto.Counter toResponse() {
            return RealtimeOperationsDto.Counter.builder()
                    .operation(operation)
                    .outcome(outcome)
                    .route(route)
                    .count(count)
                    .build();
        }
    }
}
