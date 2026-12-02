package community.board.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@RequiredArgsConstructor
public class BoardViewCountGuard {
    private static final String VIEW_COUNT_KEY_PREFIX = "board:view-count:";

    private final RedisTemplate<String, String> redisTemplate;

    @Value("${board.view-count.cooldown-seconds:600}")
    private long cooldownSeconds;

    public boolean shouldIncreaseViewCount(long boardId, String clientIp) {
        String key = VIEW_COUNT_KEY_PREFIX + boardId + ":" + normalizeClientIp(clientIp);
        try {
            Boolean accepted = redisTemplate.opsForValue()
                    .setIfAbsent(key, "1", Duration.ofSeconds(Math.max(1L, cooldownSeconds)));
            return accepted == null || accepted;
        } catch (RuntimeException exception) {
            return true;
        }
    }

    private String normalizeClientIp(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            return "unknown";
        }
        return clientIp.trim();
    }
}
