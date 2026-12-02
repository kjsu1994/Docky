package community.auth.handler;

import community.auth.utils.ErrorResponder;
import community.exception.ExceptionCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

@Slf4j
@Component
public class MemberAccessDeniedHandler implements AccessDeniedHandler {
    @Override
    public void handle(HttpServletRequest request,
                       HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException, ServletException {
        ErrorResponder.sendErrorResponse(response, ExceptionCode.ACCESS_DENIED);
        log.warn("Forbidden request rejected. code={}, errorType={}",
                ExceptionCode.ACCESS_DENIED.name(),
                accessDeniedException.getClass().getSimpleName());
    }
}
