package community.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BindingResult;

import javax.validation.ConstraintViolation;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Getter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ErrorResponse {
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
                message,
                null,
                null
        );
    }

    public static ErrorResponse of(ExceptionCode exceptionCode, String message) {
        return new ErrorResponse(
                exceptionCode.getStatus(),
                exceptionCode.name(),
                message,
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
                            error.getDefaultMessage()))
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
                            v.getMessage()))
                    .collect(Collectors.toList());
        }
    }
}
