package community.auth.handler;

import community.auth.utils.ErrorResponder;
import community.exception.ExceptionCode;
import io.jsonwebtoken.ExpiredJwtException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

@Slf4j
@Component
public class MemberAuthenticationEntryPoint implements AuthenticationEntryPoint {
    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) throws IOException, ServletException {
        Exception exception = (Exception) request.getAttribute("exception");
        ExceptionCode exceptionCode = resolveExceptionCode(exception);

        ErrorResponder.sendErrorResponse(response, exceptionCode);
        log.warn("Unauthorized request rejected. code={}, errorType={}",
                exceptionCode.name(),
                exception == null ? authException.getClass().getSimpleName() : exception.getClass().getSimpleName());
    }

    private ExceptionCode resolveExceptionCode(Exception exception) {
        if (exception instanceof ExpiredJwtException) {
            return ExceptionCode.CREDENTIALS_EXPIRED;
        }
        if (exception != null) {
            return ExceptionCode.AUTHENTICATION_FAILED;
        }
        return ExceptionCode.UNAUTHORIZED;
    }
}
