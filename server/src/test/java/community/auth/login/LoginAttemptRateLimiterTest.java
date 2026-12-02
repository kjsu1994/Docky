package community.auth.login;

import community.common.web.ClientIpResolver;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginAttemptRateLimiterTest {

    @Test
    void repeatedFailuresForSameEmailAndIpAreTemporarilyBlocked() {
        LoginAttemptRateLimiter limiter = limiter();
        MockHttpServletRequest request = request("192.0.2.10");

        for (int i = 0; i < 8; i++) {
            assertThatCode(() -> limiter.assertAllowed("User@Example.com", request)).doesNotThrowAnyException();
            limiter.recordFailure("user@example.com", request);
        }

        assertThatThrownBy(() -> limiter.assertAllowed("user@example.com", request))
                .isInstanceOf(LoginRateLimitExceededException.class);
    }

    @Test
    void successfulLoginClearsEmailScopedFailures() {
        LoginAttemptRateLimiter limiter = limiter();
        MockHttpServletRequest request = request("192.0.2.11");

        for (int i = 0; i < 8; i++) {
            limiter.recordFailure("user@example.com", request);
        }
        assertThatThrownBy(() -> limiter.assertAllowed("user@example.com", request))
                .isInstanceOf(LoginRateLimitExceededException.class);

        limiter.recordSuccess("USER@example.com", request);

        assertThatCode(() -> limiter.assertAllowed("user@example.com", request)).doesNotThrowAnyException();
    }

    @Test
    void failuresWithoutEmailAreStillLimitedByIpBucket() {
        LoginAttemptRateLimiter limiter = limiter();
        MockHttpServletRequest request = request("192.0.2.12");

        for (int i = 0; i < 80; i++) {
            limiter.recordFailure(null, request);
        }

        assertThatThrownBy(() -> limiter.assertAllowed(null, request))
                .isInstanceOf(LoginRateLimitExceededException.class);
    }

    private LoginAttemptRateLimiter limiter() {
        return new LoginAttemptRateLimiter(
                new ClientIpResolver(),
                Clock.fixed(Instant.parse("2026-06-03T00:00:00Z"), ZoneOffset.UTC)
        );
    }

    private MockHttpServletRequest request(String ip) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/members/login");
        request.setRemoteAddr(ip);
        return request;
    }
}
