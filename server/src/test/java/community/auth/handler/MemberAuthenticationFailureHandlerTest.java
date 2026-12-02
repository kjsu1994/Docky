package community.auth.handler;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.admin.sanction.service.AdminSanctionService;
import community.auth.filter.JwtAuthenticationFilter;
import community.auth.login.LoginRateLimitExceededException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.LockedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MemberAuthenticationFailureHandlerTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void rateLimitFailureReturnsTooManyRequests() throws Exception {
        MemberAuthenticationFailureHandler handler =
                new MemberAuthenticationFailureHandler(mock(AdminSanctionService.class));
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationFailure(
                new MockHttpServletRequest("POST", "/members/login"),
                response,
                new LoginRateLimitExceededException("too many attempts")
        );

        JsonNode body = objectMapper.readTree(response.getContentAsString());
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(body.path("code").asText()).isEqualTo("TOO_MANY_REQUESTS");
    }

    @Test
    void accountLockedLookupUsesJsonLoginEmailAttribute() throws Exception {
        AdminSanctionService sanctionService = mock(AdminSanctionService.class);
        when(sanctionService.getActiveSanctionInfoByEmail("locked@example.com")).thenReturn(Optional.empty());
        MemberAuthenticationFailureHandler handler = new MemberAuthenticationFailureHandler(sanctionService);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/members/login");
        request.setAttribute(JwtAuthenticationFilter.LOGIN_EMAIL_ATTRIBUTE, "locked@example.com");

        handler.onAuthenticationFailure(
                request,
                new MockHttpServletResponse(),
                new LockedException("locked")
        );

        verify(sanctionService).getActiveSanctionInfoByEmail("locked@example.com");
    }
}
