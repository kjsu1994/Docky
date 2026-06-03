package community.auth.login;

import org.springframework.security.authentication.AuthenticationServiceException;

public class LoginRateLimitExceededException extends AuthenticationServiceException {
    public LoginRateLimitExceededException(String message) {
        super(message);
    }
}
