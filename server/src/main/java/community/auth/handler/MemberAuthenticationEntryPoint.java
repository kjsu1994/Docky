package community.auth.handler;

import community.auth.utils.ErrorResponder;
import community.exception.ExceptionCode;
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
        String message = exception != null ? exception.getMessage() : authException.getMessage();

        ErrorResponder.sendErrorResponse(response, ExceptionCode.UNAUTHORIZED, message);
        log.warn("Unauthorized error happened: {}", message);
    }
}
