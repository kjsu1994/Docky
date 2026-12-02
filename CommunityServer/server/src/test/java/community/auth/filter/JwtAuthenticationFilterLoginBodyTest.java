package community.auth.filter;

import community.auth.login.LoginAttemptRateLimiter;
import community.auth.login.LoginRateLimitExceededException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterLoginBodyTest {

    @Test
    void oversizedLoginBodyIsRejectedBeforeAuthenticationManager() {
        AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(authenticationManager, null, null, null, null);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent("x".repeat(JwtAuthenticationFilter.LOGIN_REQUEST_MAX_BYTES + 1)
                .getBytes(StandardCharsets.UTF_8));

        assertThrows(AuthenticationServiceException.class,
                () -> filter.attemptAuthentication(request, new MockHttpServletResponse()));
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void rateLimitedLoginIsRejectedBeforeAuthenticationManager() {
        AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
        LoginAttemptRateLimiter rateLimiter = mock(LoginAttemptRateLimiter.class);
        doThrow(new LoginRateLimitExceededException("too many attempts"))
                .when(rateLimiter).assertAllowed(eq("blocked@example.com"), any());
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(authenticationManager, null, null, null, null, rateLimiter, null);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent("{\"email\":\"blocked@example.com\",\"password\":\"pw\"}".getBytes(StandardCharsets.UTF_8));

        assertThrows(LoginRateLimitExceededException.class,
                () -> filter.attemptAuthentication(request, new MockHttpServletResponse()));
        verifyNoInteractions(authenticationManager);
    }

    @Test
    void rememberFlagIsParsedFromLoginBody() {
        AuthenticationManager authenticationManager = mock(AuthenticationManager.class);
        when(authenticationManager.authenticate(any())).thenReturn(mock(Authentication.class));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(authenticationManager, null, null, null, null);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContent("{\"email\":\"member@example.com\",\"password\":\"pw\",\"remember\":true}".getBytes(StandardCharsets.UTF_8));

        filter.attemptAuthentication(request, new MockHttpServletResponse());

        assertThat(request.getAttribute(JwtAuthenticationFilter.LOGIN_REMEMBER_ATTRIBUTE)).isEqualTo(true);
    }
}
