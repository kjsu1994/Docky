package community.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BindingResult;

import javax.validation.ConstraintViolation;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Getter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ErrorResponse {
    private static final String DEFAULT_VALIDATION_REASON = "입력값을 확인해주세요.";
    private static final Pattern HANGUL_PATTERN = Pattern.compile("[가-힣]");
    private static final Pattern ENGLISH_LETTER_PATTERN = Pattern.compile("[A-Za-z]");
    private static final Pattern TECHNICAL_MESSAGE_PATTERN = Pattern.compile(
            "\\b(?:root_cause|stack\\s*trace|NullPointerException|IllegalArgumentException|SQLException|"
                    + "SQLIntegrityConstraintViolationException|Internal Server Error|Bad Request|Unauthorized|"
                    + "Forbidden|ORA-\\d{5}|java\\.)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private final int status;
    private final String code;
    private final String message;
    private final List<FieldError> fieldErrors;
    private final List<ConstraintViolationError> violationErrors;

    private ErrorResponse(int status, String code, String message,
                          List<FieldError> fieldErrors,
                          List<ConstraintViolationError> violationErrors) {
        this.status = status;
        this.code = code;
        this.message = message;
        this.fieldErrors = fieldErrors;
        this.violationErrors = violationErrors;
    }

    public static ErrorResponse of(BindingResult bindingResult) {
        return new ErrorResponse(
                HttpStatus.BAD_REQUEST.value(),
                ExceptionCode.INVALID_INPUT_VALUE.name(),
                ExceptionCode.INVALID_INPUT_VALUE.getMessage(),
                FieldError.of(bindingResult),
                null
        );
    }

    public static ErrorResponse of(Set<ConstraintViolation<?>> violations) {
        return new ErrorResponse(
                HttpStatus.BAD_REQUEST.value(),
                ExceptionCode.INVALID_INPUT_VALUE.name(),
                ExceptionCode.INVALID_INPUT_VALUE.getMessage(),
                null,
                ConstraintViolationError.of(violations)
        );
    }

    public static ErrorResponse of(ExceptionCode exceptionCode) {
        return new ErrorResponse(
                exceptionCode.getStatus(),
                exceptionCode.name(),
                exceptionCode.getMessage(),
                null,
                null
        );
    }

    public static ErrorResponse of(HttpStatus httpStatus, String message) {
        return new ErrorResponse(
                httpStatus.value(),
                httpStatus.name(),
                safeUserMessage(message, fallbackMessageFor(httpStatus)),
                null,
                null
        );
    }

    public static ErrorResponse of(ExceptionCode exceptionCode, String message) {
        return new ErrorResponse(
                exceptionCode.getStatus(),
                exceptionCode.name(),
                safeUserMessage(message, exceptionCode.getMessage()),
                null,
                null
        );
    }

    @Getter
    public static class FieldError {
        private final String field;
        private final Object rejectedValue;
        private final String reason;

        private FieldError(String field, Object rejectedValue, String reason) {
            this.field = field;
            this.rejectedValue = rejectedValue;
            this.reason = reason;
        }

        public static List<FieldError> of(BindingResult bindingResult) {
            return bindingResult.getFieldErrors().stream()
                    .map(error -> new FieldError(
                            error.getField(),
                            error.getRejectedValue() == null ? "" : error.getRejectedValue().toString(),
                            normalizeValidationReason(error.getDefaultMessage())))
                    .collect(Collectors.toList());
        }
    }

    @Getter
    public static class ConstraintViolationError {
        private final String propertyPath;
        private final Object rejectedValue;
        private final String reason;

        private ConstraintViolationError(String propertyPath, Object rejectedValue, String reason) {
            this.propertyPath = propertyPath;
            this.rejectedValue = rejectedValue;
            this.reason = reason;
        }

        public static List<ConstraintViolationError> of(Set<ConstraintViolation<?>> constraintViolations) {
            return constraintViolations.stream()
                    .map(v -> new ConstraintViolationError(
                            v.getPropertyPath().toString(),
                            v.getInvalidValue(),
                            normalizeValidationReason(v.getMessage())))
                    .collect(Collectors.toList());
        }
    }

    private static String normalizeValidationReason(String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            return DEFAULT_VALIDATION_REASON;
        }

        String trimmed = reason.trim();
        if ("must not be blank".equals(trimmed)) {
            return "값을 입력해주세요.";
        }
        if ("must not be empty".equals(trimmed)) {
            return "값을 1개 이상 입력해주세요.";
        }
        if ("must not be null".equals(trimmed)) {
            return "값이 필요합니다.";
        }
        if ("must be a well-formed email address".equals(trimmed)) {
            return "올바른 이메일 형식이어야 합니다.";
        }
        if (trimmed.startsWith("must be less than or equal to ")) {
            return trimmed.substring("must be less than or equal to ".length()) + " 이하여야 합니다.";
        }
        if (trimmed.startsWith("must be greater than or equal to ")) {
            return trimmed.substring("must be greater than or equal to ".length()) + " 이상이어야 합니다.";
        }
        if (trimmed.startsWith("must be greater than ")) {
            return trimmed.substring("must be greater than ".length()) + "보다 커야 합니다.";
        }
        if (trimmed.startsWith("must be less than ")) {
            return trimmed.substring("must be less than ".length()) + "보다 작아야 합니다.";
        }
        if (trimmed.startsWith("size must be between ")) {
            String range = trimmed.substring("size must be between ".length());
            int separator = range.indexOf(" and ");
            if (separator > 0) {
                return "길이는 " + range.substring(0, separator) + "자 이상 "
                        + range.substring(separator + " and ".length()) + "자 이하여야 합니다.";
            }
        }
        if (trimmed.startsWith("must match ")) {
            return "형식이 올바르지 않습니다.";
        }

        // Bean Validation 기본 메시지는 보정하고, 서비스별 한국어 문구만 그대로 유지한다.
        return safeUserMessage(reason, DEFAULT_VALIDATION_REASON);
    }

    private static String safeUserMessage(String message, String fallbackMessage) {
        if (isUserFacingKoreanMessage(message)) {
            return message.trim();
        }
        return fallbackMessage;
    }

    private static boolean isUserFacingKoreanMessage(String message) {
        if (message == null || message.trim().isEmpty()) {
            return false;
        }

        String trimmed = message.trim();
        return HANGUL_PATTERN.matcher(trimmed).find()
                && !TECHNICAL_MESSAGE_PATTERN.matcher(trimmed).find()
                && !isEnglishOnly(trimmed);
    }

    private static boolean isEnglishOnly(String message) {
        return ENGLISH_LETTER_PATTERN.matcher(message).find()
                && !HANGUL_PATTERN.matcher(message).find();
    }

    private static String fallbackMessageFor(HttpStatus httpStatus) {
        if (httpStatus == null) {
            return ExceptionCode.INTERNAL_SERVER_ERROR.getMessage();
        }
        if (httpStatus == HttpStatus.UNAUTHORIZED) {
            return ExceptionCode.UNAUTHORIZED.getMessage();
        }
        if (httpStatus == HttpStatus.FORBIDDEN) {
            return ExceptionCode.ACCESS_DENIED.getMessage();
        }
        if (httpStatus == HttpStatus.NOT_FOUND) {
            return "요청한 리소스를 찾을 수 없습니다.";
        }
        if (httpStatus.is5xxServerError()) {
            return ExceptionCode.INTERNAL_SERVER_ERROR.getMessage();
        }
        return ExceptionCode.INVALID_INPUT_VALUE.getMessage();
    }
}
