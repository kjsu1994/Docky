package community.admin.sanction.dto;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AdminSanctionDtoContractTest {
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void createRequestValidatesReasonLength() {
        AdminSanctionDto.CreateRequest request = new AdminSanctionDto.CreateRequest();
        ReflectionTestUtils.setField(request, "memberId", 7L);
        ReflectionTestUtils.setField(request, "reason", "a".repeat(501));

        Set<ConstraintViolation<AdminSanctionDto.CreateRequest>> violations = validator.validate(request);

        assertThat(violations).extracting(violation -> violation.getPropertyPath().toString())
                .contains("reason");
    }

    @Test
    void releaseRequestValidatesReasonLength() {
        AdminSanctionDto.ReleaseRequest request = new AdminSanctionDto.ReleaseRequest();
        ReflectionTestUtils.setField(request, "reason", "a".repeat(501));

        Set<ConstraintViolation<AdminSanctionDto.ReleaseRequest>> violations = validator.validate(request);

        assertThat(violations).extracting(violation -> violation.getPropertyPath().toString())
                .contains("reason");
    }

    @Test
    void releaseRequestCreateValidatesEmailFormatAndLength() {
        AdminSanctionDto.ReleaseRequestCreateRequest request = new AdminSanctionDto.ReleaseRequestCreateRequest();
        ReflectionTestUtils.setField(request, "email", "not-an-email-" + "a".repeat(100));

        Set<ConstraintViolation<AdminSanctionDto.ReleaseRequestCreateRequest>> violations = validator.validate(request);

        assertThat(violations).extracting(violation -> violation.getPropertyPath().toString())
                .contains("email");
    }
}
