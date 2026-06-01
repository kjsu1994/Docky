package community.auth.refreshtoken;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.http.ResponseEntity;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private AuthController authController;

    @BeforeEach
    void setUp() {
        authController = new AuthController(authService, refreshTokenRepository);
    }

    @Test
    void reissueAcceptsAuthorizationBearerRefreshToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader("Authorization", "Bearer refresh-token");
        when(authService.refresh("refresh-token")).thenReturn(Map.of("Authorization", "Bearer access-token"));

        ResponseEntity<Map<String, String>> result = authController.reIssueAccessToken(request, response);

        assertThat(result.getStatusCodeValue()).isEqualTo(200);
        assertThat(response.getHeader("Authorization")).isEqualTo("Bearer access-token");
        verify(authService).refresh("refresh-token");
    }

    @Test
    void reissuePrefersRefreshHeaderAndReturnsRotatedRefreshHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.addHeader("Refresh", "Bearer refresh-token");
        request.addHeader("Authorization", "Bearer stale-token");
        when(authService.refresh("refresh-token")).thenReturn(Map.of(
                "Authorization", "Bearer access-token",
                "Refresh", "next-refresh-token"
        ));

        authController.reIssueAccessToken(request, response);

        assertThat(response.getHeader("Authorization")).isEqualTo("Bearer access-token");
        assertThat(response.getHeader("Refresh")).isEqualTo("next-refresh-token");
        verify(authService).refresh("refresh-token");
    }

    @Test
    void deleteRefreshTokenReturnsStandardExceptionWhenTokenIsMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertThatThrownBy(() -> authController.deleteRefreshToken(request))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.REFRESH_TOKEN_NOT_FOUND);
    }

    @Test
    void deleteRefreshTokenUsesResolvedTokenInsteadOfOptionalGet() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Refresh", "refresh-token");
        when(refreshTokenRepository.findByRefreshToken("refresh-token")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authController.deleteRefreshToken(request))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.REFRESH_TOKEN_NOT_FOUND);
    }
}
