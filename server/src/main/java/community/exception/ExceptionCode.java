package community.exception;

import lombok.Getter;

@Getter
public enum ExceptionCode {
    // Common / Validation
    INVALID_INPUT_VALUE(400, "Invalid input value"),
    MISSING_REQUEST_PARAMETER(400, "Missing request parameter"),
    MESSAGE_NOT_READABLE(400, "Malformed JSON request"),
    METHOD_ARGUMENT_TYPE_MISMATCH(400, "Request parameter type mismatch"),
    METHOD_NOT_ALLOWED(405, "HTTP method not allowed"),
    UNSUPPORTED_MEDIA_TYPE(415, "Unsupported media type"),
    NOT_ACCEPTABLE(406, "Not acceptable"),

    // Authentication / Authorization
    UNAUTHORIZED(401, "Authentication is required"),
    AUTHENTICATION_FAILED(401, "Authentication failed"),
    BAD_CREDENTIALS(401, "Invalid email or password"),
    ACCOUNT_LOCKED(423, "Account is locked"),
    ACCOUNT_REAUTH_REQUIRED(403, "OAuth re-authentication is required"),
    ACCOUNT_DISABLED(403, "Account is disabled"),
    ACCOUNT_EXPIRED(401, "Account has expired"),
    CREDENTIALS_EXPIRED(401, "Credentials have expired"),
    ACCESS_DENIED(403, "Access is denied"),

    // Legacy auth codes used in current services
    NOT_LOGIN(401, "login, please"),
    REFRESH_TOKEN_NOT_FOUND(404, "RefreshToken not found"),
    NOT_VALIDATE(401, "Not validate token"),

    // Domain
    BOARD_CANNOT_CHANGE(403, "You do not have permission to modify this board"),
    COMMENT_CANNOT_CHANGE(403, "You do not have permission to modify this comment"),
    TODO_CANNOT_CHANGE(403, "You do not have permission to modify this todo"),

    MEMBER_NOT_FOUND(404, "Member not found"),
    ADDRESS_NOT_FOUND(404, "Address not found"),
    BOARD_NOT_FOUND(404, "Board not found"),
    COMMENT_NOT_FOUND(404, "Comment not found"),
    TODO_NOT_FOUND(404, "Todo not found"),
    UPLOAD_FILE_NOT_FOUND(404, "Upload file not found"),
    TOKEN_NOT_FOUND(404, "Token not found"),
    NOT_AUTHORIZED(403, "Not authorized"),
    PASSWORD_NOT_CONFIRMED(401, "Password is not confirmed"),
    EMAIL_VERIFICATION_NOT_FOUND(404, "Email verification request not found"),

    MEMBER_EXISTS(409, "Member already exists"),
    ACTIVE_SANCTION_EXISTS(409, "Active sanction already exists"),
    BOARD_EXISTS(409, "Board already exists"),
    COMMENT_EXISTS(409, "Comment already exists"),
    DATA_INTEGRITY_VIOLATION(409, "Data integrity violation"),

    LIKE_NOT_ACCEPTED(400, "Like is not accepted"),
    EMAIL_VERIFICATION_REQUIRED(400, "Email verification is required"),
    EMAIL_VERIFICATION_CODE_INVALID(400, "Email verification code is invalid"),
    EMAIL_VERIFICATION_CODE_EXPIRED(400, "Email verification code has expired"),
    EMAIL_VERIFICATION_REQUEST_RATE_LIMITED(429, "Email verification request is rate limited"),
    EMAIL_VERIFICATION_ATTEMPTS_EXCEEDED(429, "Email verification attempts exceeded"),
    INVEST_SYMBOL_NOT_FOUND(404, "Invest symbol not found"),
    INVEST_DATA_NOT_FOUND(404, "Invest data not found"),
    INVEST_PROVIDER_NOT_CONFIGURED(500, "Invest provider is not configured"),
    AI_PROVIDER_NOT_CONFIGURED(500, "AI provider is not configured"),
    AI_INVALID_MESSAGE(400, "AI request message is invalid"),
    AI_STREAM_NOT_SUPPORTED(400, "Streaming is not supported"),
    AI_IMAGE_TOO_LARGE(400, "AI image exceeds the allowed size"),
    UPSTREAM_API_ERROR(502, "Upstream API error"),
    INTERNAL_SERVER_ERROR(500, "Internal server error");

    private final int status;
    private final String message;

    ExceptionCode(int status, String message) {
        this.status = status;
        this.message = message;
    }
}
