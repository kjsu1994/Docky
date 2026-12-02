package community.exception;

import org.junit.jupiter.api.Test;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;

import javax.validation.ConstraintViolation;
import javax.validation.Path;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ErrorResponseValidationMessageTest {

    @Test
    void fieldErrorsNormalizeDefaultEnglishValidationMessages() {
        BindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
        bindingResult.addError(new FieldError("request", "title", "", false, null, null, "must not be blank"));
        bindingResult.addError(new FieldError("request", "limit", 201, false, null, null, "must be less than or equal to 200"));
        bindingResult.addError(new FieldError("request", "commentId", 0, false, null, null, "must be greater than 0"));
        bindingResult.addError(new FieldError("request", "reason", "", false, null, null, "신고 사유를 입력해주세요."));
        bindingResult.addError(new FieldError("request", "status", "BAD", false, null, null, "invalid enum value"));
        bindingResult.addError(new FieldError("request", "payload", "BAD", false, null, null, "root_cause: java.lang.NullPointerException"));

        ErrorResponse response = ErrorResponse.of(bindingResult);

        assertThat(response.getFieldErrors())
                .extracting(ErrorResponse.FieldError::getReason)
                .containsExactly(
                        "값을 입력해주세요.",
                        "200 이하여야 합니다.",
                        "0보다 커야 합니다.",
                        "신고 사유를 입력해주세요.",
                        "입력값을 확인해주세요.",
                        "입력값을 확인해주세요."
                );
    }

    @Test
    void constraintViolationsNormalizeDefaultEnglishValidationMessages() {
        Set<ConstraintViolation<?>> violations = Set.of(
                violation("list.size", 501, "size must be between 0 and 500"),
                violation("create.status", null, "must not be null"),
                violation("create.market", "JP", "must match \"KR|US\""),
                violation("create.email", "bad", "must be a well-formed email address"),
                violation("create.balance", -1, "must be less than 0"),
                violation("create.provider", "BAD", "provider response invalid"),
                violation("create.payload", "BAD", "Internal Server Error")
        );

        ErrorResponse response = ErrorResponse.of(violations);

        assertThat(response.getViolationErrors())
                .extracting(ErrorResponse.ConstraintViolationError::getReason)
                .containsExactlyInAnyOrder(
                        "길이는 0자 이상 500자 이하여야 합니다.",
                        "값이 필요합니다.",
                        "형식이 올바르지 않습니다.",
                        "올바른 이메일 형식이어야 합니다.",
                        "0보다 작아야 합니다.",
                        "입력값을 확인해주세요.",
                        "입력값을 확인해주세요."
                );
    }

    private ConstraintViolation<?> violation(String propertyPath, Object rejectedValue, String message) {
        ConstraintViolation<?> violation = mock(ConstraintViolation.class);
        Path path = mock(Path.class);
        when(path.toString()).thenReturn(propertyPath);
        when(violation.getPropertyPath()).thenReturn(path);
        when(violation.getInvalidValue()).thenReturn(rejectedValue);
        when(violation.getMessage()).thenReturn(message);
        return violation;
    }
}
