package community.realtime;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import community.admin.notification.service.OperationalAlertService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.PreDestroy;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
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
    private static final int METRIC_WRITE_QUEUE_CAPACITY = 2048;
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
    private final Executor metricWriteExecutor;
    private final ExecutorService managedMetricExecutor;
    private final ConcurrentHashMap<String, Counter> operationCounters = new ConcurrentHashMap<>();

    @Autowired
    public RealtimeOperationsService(RedisTemplate<String, Object> redisTemplate,
                                     MeterRegistry meterRegistry,
                                     OperationalAlertService operationalAlertService) {
        this(redisTemplate, Clock.system(KST), meterRegistry, operationalAlertService, createAsyncMetricExecutor());
    }

    RealtimeOperationsService(RedisTemplate<String, Object> redisTemplate, Clock clock) {
        this(redisTemplate, clock, null, null, null);
    }

    RealtimeOperationsService(RedisTemplate<String, Object> redisTemplate,
                              Clock clock,
                              MeterRegistry meterRegistry) {
        this(redisTemplate, clock, meterRegistry, null, null);
    }

    RealtimeOperationsService(RedisTemplate<String, Object> redisTemplate,
                              Clock clock,
                              MeterRegistry meterRegistry,
                              OperationalAlertService operationalAlertService) {
        this(redisTemplate, clock, meterRegistry, operationalAlertService, null);
    }

    private RealtimeOperationsService(RedisTemplate<String, Object> redisTemplate,
                                      Clock clock,
                                      MeterRegistry meterRegistry,
                                      OperationalAlertService operationalAlertService,
                                      ExecutorService managedMetricExecutor) {
        this.redisTemplate = redisTemplate;
        this.clock = clock;
        this.meterRegistry = meterRegistry;
        this.operationalAlertService = operationalAlertService;
        this.managedMetricExecutor = managedMetricExecutor;
        // 운영 환경에서는 Pub/Sub·STOMP 핫패스를 막지 않도록 비동기 단스레드 풀로 메트릭을 기록한다.
        this.metricWriteExecutor = managedMetricExecutor != null ? managedMetricExecutor : Runnable::run;
    }

    private static ExecutorService createAsyncMetricExecutor() {
        return new ThreadPoolExecutor(
                1,
                1,
                0L,
                TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(METRIC_WRITE_QUEUE_CAPACITY),
                runnable -> {
                    Thread thread = new Thread(runnable, "realtime-ops-metrics");
                    thread.setDaemon(true);
                    return thread;
                },
                new ThreadPoolExecutor.DiscardPolicy()
        );
    }

    @PreDestroy
    void shutdownMetricExecutor() {
        if (managedMetricExecutor != null) {
            managedMetricExecutor.shutdown();
        }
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
            List<String> bucketKeys = new ArrayList<>(windowMinutes);
            for (int offset = 0; offset < windowMinutes; offset++) {
                bucketKeys.add(bucketKey(now.minusMinutes(offset)));
            }
            RealtimeOperationsDto.LastFailure lastFailure = loadSummaryBucketsAndLastFailure(bucketKeys, counters);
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
        OffsetDateTime bucketTime = now();
        String key = bucketKey(bucketTime);
        String fieldName = field(operation, outcome, route);
        String errorType = error == null ? null : error.getClass().getSimpleName();
        String occurredAt = error == null ? null : bucketTime.format(TIME_FORMATTER);
        metricWriteExecutor.execute(() -> writeMetricToRedis(operation, outcome, route, key, fieldName, errorType, occurredAt));
    }

    private void writeMetricToRedis(String operation,
                                    String outcome,
                                    String route,
                                    String key,
                                    String fieldName,
                                    String errorType,
                                    String occurredAt) {
        try {
            Map<String, String> failureValues = errorType == null
                    ? null
                    : Map.of(
                            "operation", operation,
                            "route", route,
                            "errorType", errorType,
                            "occurredAt", occurredAt
                    );
            boolean[] pipelined = {false};
            // HINCRBY + EXPIRE(+ 실패 해시 기록)를 단일 파이프라인(1 RTT)으로 묶는다.
            redisTemplate.executePipelined(new SessionCallback<Object>() {
                @Override
                @SuppressWarnings({"unchecked", "rawtypes"})
                public Object execute(RedisOperations operations) {
                    pipelined[0] = true;
                    operations.opsForHash().increment(key, fieldName, 1L);
                    operations.expire(key, METRIC_TTL_HOURS, TimeUnit.HOURS);
                    if (failureValues != null) {
                        operations.opsForHash().putAll(LAST_FAILURE_KEY, failureValues);
                        operations.expire(LAST_FAILURE_KEY, METRIC_TTL_HOURS, TimeUnit.HOURS);
                    }
                    return null;
                }
            });
            if (!pipelined[0]) {
                redisTemplate.opsForHash().increment(key, fieldName, 1L);
                redisTemplate.expire(key, METRIC_TTL_HOURS, TimeUnit.HOURS);
                if (failureValues != null) {
                    redisTemplate.opsForHash().putAll(LAST_FAILURE_KEY, failureValues);
                    redisTemplate.expire(LAST_FAILURE_KEY, METRIC_TTL_HOURS, TimeUnit.HOURS);
                }
            }
        } catch (RuntimeException ex) {
            log.debug("Realtime operations metric write skipped. operation={}, outcome={}, errorType={}",
                    operation,
                    outcome,
                    ex.getClass().getSimpleName());
        }
    }

    private RealtimeOperationsDto.LastFailure loadSummaryBucketsAndLastFailure(List<String> bucketKeys,
                                                                               Map<String, CounterAccumulator> counters) {
        boolean[] pipelined = {false};
        // 최대 1,440개 버킷과 마지막 실패 정보를 단일 Redis 파이프라인(1 RTT)으로 일괄 조회한다.
        List<Object> pipelinedResults = redisTemplate.executePipelined(new SessionCallback<Object>() {
            @Override
            @SuppressWarnings({"unchecked", "rawtypes"})
            public Object execute(RedisOperations operations) {
                pipelined[0] = true;
                for (String key : bucketKeys) {
                    operations.opsForHash().entries(key);
                }
                operations.opsForHash().entries(LAST_FAILURE_KEY);
                return null;
            }
        });
        if (pipelined[0] && pipelinedResults != null && pipelinedResults.size() == bucketKeys.size() + 1) {
            for (int i = 0; i < bucketKeys.size(); i++) {
                accumulateMapEntries(counters, pipelinedResults.get(i));
            }
            return toLastFailure(pipelinedResults.get(bucketKeys.size()));
        }
        for (String key : bucketKeys) {
            accumulateMapEntries(counters, redisTemplate.opsForHash().entries(key));
        }
        return lastFailure();
    }

    private void accumulateMapEntries(Map<String, CounterAccumulator> counters, Object rawEntries) {
        if (!(rawEntries instanceof Map<?, ?>)) {
            return;
        }
        Map<?, ?> entries = (Map<?, ?>) rawEntries;
        if (entries.isEmpty()) {
            return;
        }
        entries.forEach((field, value) -> addCounter(counters, String.valueOf(field), toLong(value)));
    }

    private void recordMeter(String operation, String outcome, String route) {
        if (meterRegistry == null) {
            return;
        }
        String cacheKey = field(operation, outcome, route);
        Counter counter = operationCounters.computeIfAbsent(cacheKey, ignored ->
                Counter.builder("realtime.operation.events")
                        .description("Realtime fanout and replay operation events")
                        .tag("operation", operation)
                        .tag("outcome", outcome)
                        .tag("route", route)
                        .register(meterRegistry)
        );
        counter.increment();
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

    private RealtimeOperationsDto.LastFailure lastFailure() {
        return toLastFailure(redisTemplate.opsForHash().entries(LAST_FAILURE_KEY));
    }

    private RealtimeOperationsDto.LastFailure toLastFailure(Object rawValues) {
        if (!(rawValues instanceof Map<?, ?>)) {
            return null;
        }
        Map<?, ?> values = (Map<?, ?>) rawValues;
        if (values.isEmpty()) {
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
