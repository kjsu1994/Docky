package community.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import community.exception.ExceptionCode;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.validation.BindingResult;

import javax.validation.ConstraintViolationException;
import java.util.List;
import java.util.stream.Collectors;

@Getter
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ErrorResponse {

    private final int status;
    private final String code;
    private final String message;
    private final List<ValueError> valueErrors;

    private ErrorResponse(int status, String code, String message, List<ValueError> valueErrors) {
        this.status = status;
        this.code = code;
        this.message = message;
        this.valueErrors = valueErrors;
    }

    public static ErrorResponse of(HttpStatus httpStatus) {
        return new ErrorResponse(httpStatus.value(), httpStatus.name(), httpStatus.getReasonPhrase(), null);
    }

    public static ErrorResponse of(ExceptionCode exceptionCode) {
        return new ErrorResponse(exceptionCode.getStatus(), exceptionCode.name(), exceptionCode.getMessage(), null);
    }

    public static ErrorResponse of(ExceptionCode exceptionCode, String message) {
        return new ErrorResponse(exceptionCode.getStatus(), exceptionCode.name(), message, null);
    }

    public static ErrorResponse of(BindingResult bindingResult) {
        return new ErrorResponse(
                HttpStatus.BAD_REQUEST.value(),
                ExceptionCode.INVALID_INPUT_VALUE.name(),
                ExceptionCode.INVALID_INPUT_VALUE.getMessage(),
                ValueError.of(bindingResult)
        );
    }

    public static ErrorResponse of(ConstraintViolationException e) {
        return new ErrorResponse(
                HttpStatus.BAD_REQUEST.value(),
                ExceptionCode.INVALID_INPUT_VALUE.name(),
                ExceptionCode.INVALID_INPUT_VALUE.getMessage(),
                ValueError.of(e)
        );
    }

    @Getter
    public static class ValueError {
        private final String descriptor;
        private final Object rejectedValue;
        private final String reason;

        private ValueError(String descriptor, Object rejectedValue, String reason) {
            this.descriptor = descriptor;
            this.rejectedValue = rejectedValue;
            this.reason = reason;
        }

        public static List<ValueError> of(BindingResult bindingResult) {
            return bindingResult.getFieldErrors()
                    .stream()
                    .map(error -> new ValueError(
                            error.getField(),
                            error.getRejectedValue() == null ? "" : error.getRejectedValue().toString(),
                            error.getDefaultMessage()))
                    .collect(Collectors.toList());
        }

        public static List<ValueError> of(ConstraintViolationException e) {
            return e.getConstraintViolations()
                    .stream()
                    .map(error -> new ValueError(
                            error.getPropertyPath().toString(),
                            error.getInvalidValue(),
                            error.getMessage()))
                    .collect(Collectors.toList());
        }
    }
}
