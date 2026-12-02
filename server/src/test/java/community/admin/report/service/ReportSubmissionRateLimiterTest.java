package community.admin.report.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportSubmissionRateLimiterTest {

    @Test
    void recordAndAssertAllowedStartsHourlyWindowOnFirstReport() {
        RedisFixture redisFixture = redisFixture();
        ReportSubmissionRateLimiter limiter = limiter(redisFixture, 60L);
        when(redisFixture.valueOperations.increment("admin:content-report:member-hourly:3")).thenReturn(1L);

        limiter.recordAndAssertAllowed(3L);

        verify(redisFixture.redisTemplate).expire("admin:content-report:member-hourly:3", Duration.ofHours(1));
    }

    @Test
    void recordAndAssertAllowedRejectsReportsOverHourlyLimit() {
        RedisFixture redisFixture = redisFixture();
        ReportSubmissionRateLimiter limiter = limiter(redisFixture, 60L);
        when(redisFixture.valueOperations.increment("admin:content-report:member-hourly:3")).thenReturn(61L);

        assertThatThrownBy(() -> limiter.recordAndAssertAllowed(3L))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.PUBLIC_REQUEST_RATE_LIMITED));
    }

    @Test
    void recordAndAssertAllowedFallsBackToAllowWhenRedisFails() {
        RedisFixture redisFixture = redisFixture();
        ReportSubmissionRateLimiter limiter = limiter(redisFixture, 60L);
        when(redisFixture.valueOperations.increment(anyString())).thenThrow(new RuntimeException("redis down"));

        assertThatCode(() -> limiter.recordAndAssertAllowed(3L)).doesNotThrowAnyException();
    }

    private ReportSubmissionRateLimiter limiter(RedisFixture redisFixture, long maxReportsPerMemberPerHour) {
        ReportSubmissionRateLimiter limiter = new ReportSubmissionRateLimiter(redisFixture.redisTemplate);
        ReflectionTestUtils.setField(limiter, "maxReportsPerMemberPerHour", maxReportsPerMemberPerHour);
        return limiter;
    }

    private RedisFixture redisFixture() {
        @SuppressWarnings("unchecked")
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(anyString())).thenReturn(1L);
        return new RedisFixture(redisTemplate, valueOperations);
    }

    private static class RedisFixture {
        private final RedisTemplate<String, String> redisTemplate;
        private final ValueOperations<String, String> valueOperations;

        private RedisFixture(RedisTemplate<String, String> redisTemplate,
                             ValueOperations<String, String> valueOperations) {
            this.redisTemplate = redisTemplate;
            this.valueOperations = valueOperations;
        }
    }
}
