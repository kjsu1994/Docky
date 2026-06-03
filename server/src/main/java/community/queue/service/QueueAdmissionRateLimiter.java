package community.queue.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;

@Slf4j
@Component
@RequiredArgsConstructor
public class QueueAdmissionRateLimiter {
    private static final String ANONYMOUS_CLIENT_IDS_BY_IP_PREFIX = "queue:anonymous-client-ids:ip:";
    private static final int CLIENT_IP_KEY_SEGMENT_MAX_LENGTH = 80;

    private final RedisTemplate<String, String> redisTemplate;

    @Value("${queue.anonymous-client.max-distinct-per-ip-per-hour:120}")
    private long maxDistinctAnonymousClientsPerIpPerHour;

    public void recordAnonymousClientIdAndAssertAllowed(String clientIp, String clientId) {
        if (maxDistinctAnonymousClientsPerIpPerHour <= 0 || !StringUtils.hasText(clientId)) {
            return;
        }

        String normalizedClientIp = normalizeClientIp(clientIp);
        String key = ANONYMOUS_CLIENT_IDS_BY_IP_PREFIX + normalizedClientIp;
        try {
            if (Boolean.TRUE.equals(redisTemplate.opsForSet().isMember(key, clientId))) {
                return;
            }

            Long currentSize = redisTemplate.opsForSet().size(key);
            if (currentSize != null && currentSize >= maxDistinctAnonymousClientsPerIpPerHour) {
                throw new BusinessLogicException(ExceptionCode.PUBLIC_REQUEST_RATE_LIMITED);
            }

            Long added = redisTemplate.opsForSet().add(key, clientId);
            if (added != null && added > 0L) {
                redisTemplate.expire(key, Duration.ofHours(1));
            }

            Long updatedSize = redisTemplate.opsForSet().size(key);
            if (updatedSize != null && updatedSize > maxDistinctAnonymousClientsPerIpPerHour) {
                redisTemplate.opsForSet().remove(key, clientId);
                throw new BusinessLogicException(ExceptionCode.PUBLIC_REQUEST_RATE_LIMITED);
            }
        } catch (BusinessLogicException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.warn("Anonymous queue admission rate limit skipped because Redis is unavailable. clientIp={}", normalizedClientIp, exception);
        }
    }

    private String normalizeClientIp(String clientIp) {
        if (!StringUtils.hasText(clientIp)) {
            return "unknown";
        }
        String trimmed = clientIp.trim();
        if (trimmed.length() <= CLIENT_IP_KEY_SEGMENT_MAX_LENGTH) {
            return trimmed;
        }
        return trimmed.substring(0, CLIENT_IP_KEY_SEGMENT_MAX_LENGTH);
    }
}
