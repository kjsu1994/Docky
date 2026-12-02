package community.auth.handler;

import community.admin.sanction.dto.AdminSanctionDto;
import community.admin.sanction.service.AdminSanctionService;
import community.auth.filter.JwtAuthenticationFilter;
import community.auth.login.LoginRateLimitExceededException;
import community.auth.utils.ErrorResponder;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AccountExpiredException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class MemberAuthenticationFailureHandler implements AuthenticationFailureHandler {
    private final AdminSanctionService adminSanctionService;

    @Override
    public void onAuthenticationFailure(HttpServletRequest request,
                                        HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {
        ExceptionCode code = resolveExceptionCode(exception);
        log.warn("Authentication failed. code={}, errorType={}", code.name(), exception.getClass().getSimpleName());
        if (isRateLimitCause(exception)) {
            ErrorResponder.sendErrorResponse(response, HttpStatus.TOO_MANY_REQUESTS);
            return;
        }
        if (code == ExceptionCode.ACCOUNT_LOCKED || isAccountLockedCause(exception)) {
            String email = loginEmail(request);
            Optional<AdminSanctionDto.ActiveInfoResponse> sanctionInfo = adminSanctionService.getActiveSanctionInfoByEmail(email);
            ErrorResponder.sendAccountLockedResponse(response, sanctionInfo.orElse(null));
            return;
        }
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
            if (ExceptionCode.TEMPORARY_PASSWORD_EXPIRED.getMessage().equals(exception.getMessage())) {
                return ExceptionCode.TEMPORARY_PASSWORD_EXPIRED;
            }
            return ExceptionCode.CREDENTIALS_EXPIRED;
        }
        return ExceptionCode.AUTHENTICATION_FAILED;
    }

    private boolean isAccountLockedCause(AuthenticationException exception) {
        Throwable cursor = exception;
        while (cursor != null) {
            if (cursor instanceof LockedException) {
                return true;
            }
            if (cursor instanceof BusinessLogicException) {
                BusinessLogicException be = (BusinessLogicException) cursor;
                if (be.getExceptionCode() == ExceptionCode.ACCOUNT_LOCKED) {
                    return true;
                }
            }
            if (cursor instanceof InternalAuthenticationServiceException || cursor instanceof AuthenticationServiceException) {
                // continue traversing cause chain
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    private boolean isRateLimitCause(AuthenticationException exception) {
        Throwable cursor = exception;
        while (cursor != null) {
            if (cursor instanceof LoginRateLimitExceededException) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    private String loginEmail(HttpServletRequest request) {
        Object email = request.getAttribute(JwtAuthenticationFilter.LOGIN_EMAIL_ATTRIBUTE);
        if (email instanceof String) {
            return (String) email;
        }
        return request.getParameter("email");
    }
}
