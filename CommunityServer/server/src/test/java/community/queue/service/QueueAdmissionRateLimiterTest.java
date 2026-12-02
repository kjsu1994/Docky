package community.queue.service;

import community.exception.BusinessLogicException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QueueAdmissionRateLimiterTest {
    private static final String RATE_KEY = "queue:anonymous-client-ids:ip:203.0.113.20";

    private RedisTemplate<String, String> redisTemplate;
    private SetOperations<String, String> setOperations;
    private QueueAdmissionRateLimiter limiter;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(RedisTemplate.class);
        setOperations = mock(SetOperations.class);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        limiter = new QueueAdmissionRateLimiter(redisTemplate);
        ReflectionTestUtils.setField(limiter, "maxDistinctAnonymousClientsPerIpPerHour", 2L);
    }

    @Test
    void knownAnonymousClientDoesNotIncreaseCardinality() {
        when(setOperations.isMember(RATE_KEY, "web-browser-1")).thenReturn(true);

        limiter.recordAnonymousClientIdAndAssertAllowed("203.0.113.20", "web-browser-1");

        verify(setOperations, never()).add(anyString(), anyString());
    }

    @Test
    void newAnonymousClientIsRecordedWithHourlyExpiry() {
        when(setOperations.isMember(RATE_KEY, "web-browser-1")).thenReturn(false);
        when(setOperations.size(RATE_KEY)).thenReturn(0L, 1L);
        when(setOperations.add(RATE_KEY, "web-browser-1")).thenReturn(1L);

        limiter.recordAnonymousClientIdAndAssertAllowed("203.0.113.20", "web-browser-1");

        verify(setOperations).add(RATE_KEY, "web-browser-1");
        verify(redisTemplate).expire(RATE_KEY, Duration.ofHours(1));
    }

    @Test
    void rejectsNewAnonymousClientWhenIpWindowIsFullBeforeWrite() {
        when(setOperations.isMember(RATE_KEY, "web-browser-3")).thenReturn(false);
        when(setOperations.size(RATE_KEY)).thenReturn(2L);

        assertThatThrownBy(() -> limiter.recordAnonymousClientIdAndAssertAllowed("203.0.113.20", "web-browser-3"))
                .isInstanceOf(BusinessLogicException.class);

        verify(setOperations, never()).add(anyString(), anyString());
    }

    @Test
    void removesClientAndRejectsIfRacePushesWindowOverLimit() {
        when(setOperations.isMember(RATE_KEY, "web-browser-3")).thenReturn(false);
        when(setOperations.size(RATE_KEY)).thenReturn(1L, 3L);
        when(setOperations.add(RATE_KEY, "web-browser-3")).thenReturn(1L);

        assertThatThrownBy(() -> limiter.recordAnonymousClientIdAndAssertAllowed("203.0.113.20", "web-browser-3"))
                .isInstanceOf(BusinessLogicException.class);

        verify(setOperations).remove(RATE_KEY, "web-browser-3");
    }
}
