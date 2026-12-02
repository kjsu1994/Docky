package community.board.service;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BoardViewCountGuardTest {

    @Test
    void acceptsFirstViewWithinCooldownWindow() {
        Fixture fixture = fixture();
        when(fixture.valueOperations.setIfAbsent(
                "board:view-count:10:203.0.113.10",
                "1",
                Duration.ofSeconds(600)
        )).thenReturn(true);

        boolean accepted = fixture.guard.shouldIncreaseViewCount(10L, "203.0.113.10");

        assertThat(accepted).isTrue();
        verify(fixture.valueOperations).setIfAbsent(
                "board:view-count:10:203.0.113.10",
                "1",
                Duration.ofSeconds(600)
        );
    }

    @Test
    void rejectsDuplicateViewWithinCooldownWindow() {
        Fixture fixture = fixture();
        when(fixture.valueOperations.setIfAbsent(any(), eq("1"), any(Duration.class))).thenReturn(false);

        boolean accepted = fixture.guard.shouldIncreaseViewCount(10L, "203.0.113.10");

        assertThat(accepted).isFalse();
    }

    @Test
    void allowsViewCountWhenRedisResultIsIndeterminate() {
        Fixture fixture = fixture();
        when(fixture.valueOperations.setIfAbsent(any(), eq("1"), any(Duration.class))).thenReturn(null);

        boolean accepted = fixture.guard.shouldIncreaseViewCount(10L, "203.0.113.10");

        assertThat(accepted).isTrue();
    }

    @Test
    void fallsBackToAllowWhenRedisFails() {
        Fixture fixture = fixture();
        when(fixture.redisTemplate.opsForValue()).thenThrow(new IllegalStateException("redis down"));

        boolean accepted = fixture.guard.shouldIncreaseViewCount(10L, "203.0.113.10");

        assertThat(accepted).isTrue();
    }

    private Fixture fixture() {
        @SuppressWarnings("unchecked")
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        BoardViewCountGuard guard = new BoardViewCountGuard(redisTemplate);
        ReflectionTestUtils.setField(guard, "cooldownSeconds", 600L);
        return new Fixture(guard, redisTemplate, valueOperations);
    }

    private static class Fixture {
        private final BoardViewCountGuard guard;
        private final RedisTemplate<String, String> redisTemplate;
        private final ValueOperations<String, String> valueOperations;

        private Fixture(BoardViewCountGuard guard,
                        RedisTemplate<String, String> redisTemplate,
                        ValueOperations<String, String> valueOperations) {
            this.guard = guard;
            this.redisTemplate = redisTemplate;
            this.valueOperations = valueOperations;
        }
    }
}
