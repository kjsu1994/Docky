package community.member.dto;

import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MemberDtoContractTest {
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void signupRequestValidatesPublicStringLengths() {
        MemberDto.Post request = new MemberDto.Post();
        request.setEmail("a".repeat(95) + "@test.com");
        request.setName("a".repeat(51));
        request.setAddress("a".repeat(201));
        request.setPhone("010-1234-5678");
        request.setPassword("Password1!");

        Set<ConstraintViolation<MemberDto.Post>> violations = validator.validate(request);

        assertThat(violations).extracting(violation -> violation.getPropertyPath().toString())
                .contains("email", "name", "address");
    }

    @Test
    void emailVerificationRequestsValidateEmailLength() {
        MemberDto.EmailVerificationSendRequest request = new MemberDto.EmailVerificationSendRequest();
        request.setEmail("a".repeat(95) + "@test.com");

        Set<ConstraintViolation<MemberDto.EmailVerificationSendRequest>> violations = validator.validate(request);

        assertThat(violations).extracting(violation -> violation.getPropertyPath().toString())
                .contains("email");
    }
}
