package community.auth.refreshtoken;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.auth.session.AuthSessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.servlet.http.Cookie;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

    @Mock
    private AuthSessionService authSessionService;

    private AuthController authController;

    @BeforeEach
    void setUp() {
        authController = new AuthController(authService, new RefreshTokenCookieService(), authSessionService);
    }

    @Test
    void reissueAcceptsAuthorizationBearerRefreshToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader("Authorization", "Bearer refresh-token");
        when(authService.refresh(eq("refresh-token"), eq(request))).thenReturn(Map.of(
                "Authorization", "Bearer access-token",
                AuthService.REFRESH_COOKIE_MAX_AGE_SECONDS, "3600"
        ));

        ResponseEntity<Map<String, String>> result = authController.reIssueAccessToken(request, response);

        assertThat(result.getStatusCodeValue()).isEqualTo(200);
        assertThat(response.getHeader("Authorization")).isEqualTo("Bearer access-token");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(response.getHeader("Pragma")).isEqualTo("no-cache");
        assertThat(response.getHeaders("Set-Cookie")).anySatisfy(cookie ->
                assertThat(cookie).contains(RefreshTokenCookieService.REFRESH_TOKEN_COOKIE_NAME + "=refresh-token"));
        verify(authService).refresh("refresh-token", request);
    }

    @Test
    void reissuePrefersRefreshHeaderAndReturnsRotatedRefreshCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader("Refresh", "Bearer refresh-token");
        request.addHeader("Authorization", "Bearer stale-token");
        when(authService.refresh(eq("refresh-token"), eq(request))).thenReturn(Map.of(
                "Authorization", "Bearer access-token",
                "Refresh", "next-refresh-token",
                AuthService.REFRESH_COOKIE_MAX_AGE_SECONDS, "3600"
        ));

        authController.reIssueAccessToken(request, response);

        assertThat(response.getHeader("Authorization")).isEqualTo("Bearer access-token");
        assertThat(response.getHeader("Refresh")).isNull();
        assertThat(response.getHeaders("Set-Cookie")).anySatisfy(cookie ->
                assertThat(cookie).contains(RefreshTokenCookieService.REFRESH_TOKEN_COOKIE_NAME + "=next-refresh-token")
                        .contains("HttpOnly"));
        verify(authService).refresh("refresh-token", request);
    }

    @Test
    void reissuePrefersRefreshCookieBeforeLegacyHeaders() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.setCookies(new Cookie(RefreshTokenCookieService.REFRESH_TOKEN_COOKIE_NAME, "cookie-refresh-token"));
        request.addHeader("Refresh", "Bearer header-refresh-token");
        when(authService.refresh(eq("cookie-refresh-token"), eq(request))).thenReturn(Map.of(
                "Authorization", "Bearer access-token",
                AuthService.REFRESH_COOKIE_MAX_AGE_SECONDS, "3600"
        ));

        authController.reIssueAccessToken(request, response);

        assertThat(response.getHeader("Authorization")).isEqualTo("Bearer access-token");
        verify(authService).refresh("cookie-refresh-token", request);
    }

    @Test
    void reissueRejectsGetRequests() throws Exception {
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(authController).build();

        mockMvc.perform(get("/auth/reissue")
                        .header("Refresh", "refresh-token"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void deleteRefreshTokenReturnsStandardExceptionWhenTokenIsMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> authController.deleteRefreshToken(request, response))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.REFRESH_TOKEN_NOT_FOUND);
    }

    @Test
    void reissueRejectsOversizedRefreshHeaderBeforeServiceCall() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader("Refresh", "Bearer " + "a".repeat(4097));

        assertThatThrownBy(() -> authController.reIssueAccessToken(request, response))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.NOT_VALIDATE);

        verify(authService, never()).refresh(eq("a".repeat(4097)), eq(request));
    }

    @Test
    void deleteRefreshTokenDelegatesCurrentSessionRevoke() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Refresh", "refresh-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        authController.deleteRefreshToken(request, response);

        verify(authSessionService).revokeCurrentSession(request);
        assertThat(response.getHeaders("Set-Cookie")).anySatisfy(cookie ->
                assertThat(cookie).contains(RefreshTokenCookieService.REFRESH_TOKEN_COOKIE_NAME + "=")
                        .contains("Max-Age=0"));
    }

    @Test
    void deleteRefreshTokenAcceptsCookieRefreshToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(RefreshTokenCookieService.REFRESH_TOKEN_COOKIE_NAME, "cookie-refresh-token"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        authController.deleteRefreshToken(request, response);

        verify(authSessionService).revokeCurrentSession(request);
        assertThat(response.getHeaders("Set-Cookie")).anySatisfy(cookie ->
                assertThat(cookie).contains(RefreshTokenCookieService.REFRESH_TOKEN_COOKIE_NAME + "=")
                        .contains("Max-Age=0"));
    }
}
