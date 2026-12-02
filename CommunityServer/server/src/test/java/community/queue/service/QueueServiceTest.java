package community.queue.service;

import community.queue.config.QueueAdmissionProperties;
import community.queue.dto.QueueResponseDto;
import community.stats.service.AnomalyDetectionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings("unchecked")
class QueueServiceTest {

    private static final String WAITING_KEY = "queue:waiting";
    private static final String ACTIVE_KEY = "queue:active";
    private static final String ACTIVE_EXPIRES_KEY = "queue:active:expires";
    private static final String RESUME_SCORE_PREFIX = "queue:resume:score:";
    private static final String QUEUE_BLOCK_PREFIX = "queue:block:user:";

    private RedisTemplate<String, Object> redisTemplate;
    private SetOperations<String, Object> setOperations;
    private ZSetOperations<String, Object> zSetOperations;
    private ValueOperations<String, Object> valueOperations;
    private AnomalyDetectionService anomalyDetectionService;
    private QueueAdmissionProperties queueAdmissionProperties;
    private QueueService queueService;
    private List<Object> pipelinedResults;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(RedisTemplate.class);
        setOperations = mock(SetOperations.class);
        zSetOperations = mock(ZSetOperations.class);
        valueOperations = mock(ValueOperations.class);
        anomalyDetectionService = mock(AnomalyDetectionService.class);
        queueAdmissionProperties = new QueueAdmissionProperties();
        queueService = new QueueService(redisTemplate, anomalyDetectionService, queueAdmissionProperties);
        pipelinedResults = List.of();

        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        when(redisTemplate.opsForZSet()).thenReturn(zSetOperations);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(anomalyDetectionService.evaluate(anyString(), anyString(), anyLong()))
                .thenReturn(new AnomalyDetectionService.DetectionResult("queue", "member", 1L, 0.0, false, false, false));
        RedisOperations<String, Object> redisOperations = mock(RedisOperations.class);
        when(redisOperations.opsForSet()).thenReturn(setOperations);
        when(redisOperations.opsForZSet()).thenReturn(zSetOperations);
        when(redisTemplate.executePipelined(any(SessionCallback.class))).thenAnswer(invocation -> {
            SessionCallback<Object> callback = invocation.getArgument(0);
            callback.execute(redisOperations);
            return pipelinedResults;
        });
        when(zSetOperations.rangeByScore(eq(ACTIVE_EXPIRES_KEY), eq(0.0), anyDouble(), eq(0L), eq(200L))).thenReturn(Set.of());
    }

    @Test
    void blockedStatusEvictsUserFromAllQueueIndexes() {
        when(anomalyDetectionService.evaluate("queue.status", "member-1", 120L))
                .thenReturn(new AnomalyDetectionService.DetectionResult("queue.status", "member-1", 1L, 0.0, false, false, false));
        when(redisTemplate.hasKey(QUEUE_BLOCK_PREFIX + "member-1")).thenReturn(true);
        when(zSetOperations.zCard(WAITING_KEY)).thenReturn(3L);

        QueueResponseDto response = queueService.getQueueStatus("member-1");

        assertThat(response.getStatus()).isEqualTo("BLOCKED");
        verify(setOperations).remove(ACTIVE_KEY, "member-1");
        verify(zSetOperations).remove(WAITING_KEY, "member-1");
        verify(zSetOperations).remove(ACTIVE_EXPIRES_KEY, "member-1");
        verify(redisTemplate).delete(RESUME_SCORE_PREFIX + "member-1");
    }

    @Test
    void blockedCandidatesAreEvictedSoNextWaitingUserCanBeAllowed() {
        when(setOperations.size(ACTIVE_KEY)).thenReturn(0L);
        when(zSetOperations.range(WAITING_KEY, 0, 2)).thenReturn(Set.of("blocked-user", "open-user"));
        when(redisTemplate.hasKey(QUEUE_BLOCK_PREFIX + "blocked-user")).thenReturn(true);
        when(redisTemplate.hasKey(QUEUE_BLOCK_PREFIX + "open-user")).thenReturn(false);
        when(zSetOperations.score(WAITING_KEY, "open-user")).thenReturn((double) System.currentTimeMillis());

        queueService.allowEntry(1);

        verify(zSetOperations).remove(WAITING_KEY, "blocked-user");
        verify(setOperations).add(ACTIVE_KEY, "open-user");
        verify(zSetOperations).remove(WAITING_KEY, "open-user");
        verify(zSetOperations).add(eq(ACTIVE_EXPIRES_KEY), eq("open-user"), anyDouble());
        verify(redisTemplate, org.mockito.Mockito.atLeastOnce()).executePipelined(any(SessionCallback.class));
    }

    @Test
    void expiredActiveCleanupIsBatchBoundedAndPipelined() {
        when(zSetOperations.rangeByScore(eq(ACTIVE_EXPIRES_KEY), eq(0.0), anyDouble(), eq(0L), eq(200L)))
                .thenReturn(Set.of("expired-1", "expired-2"));
        when(setOperations.size(ACTIVE_KEY)).thenReturn(0L);
        when(zSetOperations.range(WAITING_KEY, 0, 2)).thenReturn(Set.of());

        queueService.allowEntry(1);

        verify(zSetOperations).rangeByScore(eq(ACTIVE_EXPIRES_KEY), eq(0.0), anyDouble(), eq(0L), eq(200L));
        verify(zSetOperations, never()).rangeByScore(eq(ACTIVE_EXPIRES_KEY), eq(0.0), anyDouble());
        verify(setOperations).remove(ACTIVE_KEY, "expired-1");
        verify(setOperations).remove(ACTIVE_KEY, "expired-2");
        verify(zSetOperations).remove(ACTIVE_EXPIRES_KEY, "expired-1");
        verify(zSetOperations).remove(ACTIVE_EXPIRES_KEY, "expired-2");
        verify(redisTemplate).executePipelined(any(SessionCallback.class));
    }

    @Test
    void statusReadsWaitingSnapshotWithSinglePipeline() {
        double waitingScore = System.currentTimeMillis() - 6_000.0;
        pipelinedResults = List.of(false, false, 1L, 5L, waitingScore, 12L);

        QueueResponseDto response = queueService.getQueueStatus("member-2");

        assertThat(response.getStatus()).isEqualTo("WAITING");
        assertThat(response.getRank()).isEqualTo(2L);
        assertThat(response.getTotalWaiting()).isEqualTo(5L);
        assertThat(response.getExpectedTime()).isEqualTo(2L);
        assertThat(response.getWaitedSeconds()).isGreaterThanOrEqualTo(5L);
        assertThat(response.getRejoinGraceSeconds()).isEqualTo(12L);
        assertThat(response.getPollIntervalSeconds()).isEqualTo(2L);
        verify(redisTemplate).executePipelined(any(SessionCallback.class));
        verify(redisTemplate, never()).hasKey(QUEUE_BLOCK_PREFIX + "member-2");
        verify(redisTemplate, never()).getExpire(RESUME_SCORE_PREFIX + "member-2", TimeUnit.SECONDS);
    }

    @Test
    void statusReadsActiveSnapshotWithSinglePipeline() {
        pipelinedResults = Arrays.asList(false, true, null, 8L, null, 20L);

        QueueResponseDto response = queueService.getQueueStatus("member-3");

        assertThat(response.getStatus()).isEqualTo("ALLOWED");
        assertThat(response.getTotalWaiting()).isEqualTo(8L);
        assertThat(response.getRejoinGraceSeconds()).isEqualTo(20L);
        verify(redisTemplate).executePipelined(any(SessionCallback.class));
        verify(redisTemplate, never()).getExpire(RESUME_SCORE_PREFIX + "member-3", TimeUnit.SECONDS);
    }

    @Test
    void allowEntryIgnoresNonPositiveCountsBeforeCandidateLookup() {
        queueService.allowEntry(0);

        verify(zSetOperations, never()).range(eq(WAITING_KEY), eq(0L), anyLong());
        verify(setOperations, never()).size(ACTIVE_KEY);
    }

    @Test
    void autoModeAllowsImmediatelyWhenThereIsCapacityAndNoWaitingUser() {
        pipelinedResults = Arrays.asList(false, false, null, 0L, null, 0L);
        when(setOperations.size(ACTIVE_KEY)).thenReturn(0L);

        QueueResponseDto response = queueService.joinQueue("member-auto");

        assertThat(response.getStatus()).isEqualTo("ALLOWED");
        assertThat(response.getRank()).isEqualTo(-1L);
        verify(setOperations).add(ACTIVE_KEY, "member-auto");
        verify(zSetOperations, never()).add(eq(WAITING_KEY), eq("member-auto"), anyDouble());
    }

    @Test
    void autoModeQueuesWhenActiveCapacityIsFull() {
        queueAdmissionProperties.setMaxActiveUsers(1);
        pipelinedResults = Arrays.asList(false, false, null, 0L, null, 0L);
        when(setOperations.size(ACTIVE_KEY)).thenReturn(1L);
        when(zSetOperations.add(eq(WAITING_KEY), eq("member-full"), anyDouble())).thenAnswer(invocation -> {
            pipelinedResults = Arrays.asList(false, false, 0L, 1L, invocation.getArgument(2), 60L);
            return true;
        });

        QueueResponseDto response = queueService.joinQueue("member-full");

        assertThat(response.getStatus()).isEqualTo("WAITING");
        assertThat(response.getRank()).isEqualTo(1L);
        verify(zSetOperations).add(eq(WAITING_KEY), eq("member-full"), anyDouble());
        verify(setOperations, never()).add(ACTIVE_KEY, "member-full");
    }

    @Test
    void forcedModeQueuesEvenWhenThereIsCapacity() {
        queueAdmissionProperties.setMode(QueueAdmissionProperties.Mode.FORCED);
        pipelinedResults = Arrays.asList(false, false, null, 0L, null, 0L);
        when(setOperations.size(ACTIVE_KEY)).thenReturn(0L);
        when(zSetOperations.add(eq(WAITING_KEY), eq("member-forced"), anyDouble())).thenAnswer(invocation -> {
            pipelinedResults = Arrays.asList(false, false, 0L, 1L, invocation.getArgument(2), 60L);
            return true;
        });

        QueueResponseDto response = queueService.joinQueue("member-forced");

        assertThat(response.getStatus()).isEqualTo("WAITING");
        verify(zSetOperations).add(eq(WAITING_KEY), eq("member-forced"), anyDouble());
        verify(setOperations, never()).add(ACTIVE_KEY, "member-forced");
    }

    @Test
    void offModeAllowsExistingWaitingUserImmediately() {
        queueAdmissionProperties.setMode(QueueAdmissionProperties.Mode.OFF);
        pipelinedResults = Arrays.asList(false, false, 4L, 8L, (double) System.currentTimeMillis(), 30L);

        QueueResponseDto response = queueService.getQueueStatus("member-off");

        assertThat(response.getStatus()).isEqualTo("ALLOWED");
        assertThat(response.getTotalWaiting()).isEqualTo(7L);
        verify(setOperations).add(ACTIVE_KEY, "member-off");
        verify(zSetOperations).remove(WAITING_KEY, "member-off");
    }
}
