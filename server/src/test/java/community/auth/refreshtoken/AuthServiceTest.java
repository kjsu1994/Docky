package community.auth.refreshtoken;

import community.auth.jwt.JwtTokenizer;
import community.auth.oauth2.Oauth2MemberSuccessHandler;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.repository.MemberRepository;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private JwtTokenizer jwtTokenizer;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private MemberRepository memberRepository;

    @Mock
    private Oauth2MemberSuccessHandler oauth2MemberSuccessHandler;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(jwtTokenizer, refreshTokenRepository, memberRepository, oauth2MemberSuccessHandler);
    }

    @Test
    void refreshRejectsBlankTokenBeforeJwtParsing() {
        assertThatThrownBy(() -> authService.refresh(" "))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.REFRESH_TOKEN_NOT_FOUND);

        verify(refreshTokenRepository, never()).findByRefreshToken(anyString());
    }

    @Test
    void refreshConvertsJwtParserFailuresToStandardUnauthorizedError() {
        when(jwtTokenizer.validateToken("broken-token")).thenThrow(new JwtException("broken"));

        assertThatThrownBy(() -> authService.refresh("broken-token"))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.NOT_VALIDATE);

        verify(refreshTokenRepository, never()).findByRefreshToken(anyString());
    }

    @Test
    void refreshConvertsMalformedJwtPayloadToStandardUnauthorizedError() {
        String token = "header.bm90LWpzb24.signature";
        when(jwtTokenizer.validateToken(token)).thenReturn(true);

        assertThatThrownBy(() -> authService.refresh(token))
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.NOT_VALIDATE);

        verify(refreshTokenRepository, never()).findByRefreshToken(anyString());
    }
}
