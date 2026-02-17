package community.auth.handler;

import community.auth.utils.ErrorResponder;
import community.exception.ExceptionCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AccountExpiredException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

@Slf4j
public class MemberAuthenticationFailureHandler implements AuthenticationFailureHandler {
    @Override
    public void onAuthenticationFailure(HttpServletRequest request,
                                        HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {
        log.error("# Authentication failed: {}", exception.getMessage());

        ExceptionCode code = resolveExceptionCode(exception);
        ErrorResponder.sendErrorResponse(response, code);
    }

    private ExceptionCode resolveExceptionCode(AuthenticationException exception) {
        if (exception instanceof BadCredentialsException) {
            return ExceptionCode.BAD_CREDENTIALS;
        }
        if (exception instanceof LockedException) {
            return ExceptionCode.ACCOUNT_LOCKED;
        }
        if (exception instanceof DisabledException) {
            return ExceptionCode.ACCOUNT_DISABLED;
        }
        if (exception instanceof AccountExpiredException) {
            return ExceptionCode.ACCOUNT_EXPIRED;
        }
        if (exception instanceof CredentialsExpiredException) {
            return ExceptionCode.CREDENTIALS_EXPIRED;
        }
        return ExceptionCode.AUTHENTICATION_FAILED;
    }
}
