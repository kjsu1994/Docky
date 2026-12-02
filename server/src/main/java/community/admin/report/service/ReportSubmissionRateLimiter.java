package community.admin.report.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReportSubmissionRateLimiter {
    private static final String MEMBER_HOURLY_KEY_PREFIX = "admin:content-report:member-hourly:";

    private final RedisTemplate<String, String> redisTemplate;

    @Value("${admin.report.submission.max-per-member-per-hour:60}")
    private long maxReportsPerMemberPerHour;

    public void recordAndAssertAllowed(long memberId) {
        if (memberId <= 0 || maxReportsPerMemberPerHour <= 0) {
            return;
        }

        String key = MEMBER_HOURLY_KEY_PREFIX + memberId;
        try {
            Long updatedCount = redisTemplate.opsForValue().increment(key);
            if (updatedCount != null && updatedCount == 1L) {
                redisTemplate.expire(key, Duration.ofHours(1));
            }
            if (updatedCount != null && updatedCount > maxReportsPerMemberPerHour) {
                throw new BusinessLogicException(ExceptionCode.PUBLIC_REQUEST_RATE_LIMITED);
            }
        } catch (BusinessLogicException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.warn("Report submission rate limit skipped because Redis is unavailable. memberId={}", memberId, exception);
        }
    }
}
