package community.admin.role.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AdminRoleDtoContractTest {
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void roleUpdateRequestDeserializesRolesAndReason() throws Exception {
        AdminRoleDto.RoleUpdateRequest request = objectMapper.readValue(
                "{\"roles\":[\"ROLE_USER\",\"ROLE_ADMIN\"],\"reason\":\"audit\"}",
                AdminRoleDto.RoleUpdateRequest.class
        );

        assertThat(request.getRoles()).containsExactly("ROLE_USER", "ROLE_ADMIN");
        assertThat(request.getReason()).isEqualTo("audit");
    }

    @Test
    void roleUpdateRequestRejectsOversizedRolePayloadsBeforeServiceLogic() throws Exception {
        AdminRoleDto.RoleUpdateRequest tooManyRoles = objectMapper.readValue(
                "{\"roles\":[\"ROLE_USER\",\"ROLE_ADMIN\",\"ROLE_MASTER\",\"ROLE_EXTRA\"],\"reason\":\"audit\"}",
                AdminRoleDto.RoleUpdateRequest.class
        );
        AdminRoleDto.RoleUpdateRequest longRoleName = objectMapper.readValue(
                "{\"roles\":[\"" + "A".repeat(31) + "\"],\"reason\":\"audit\"}",
                AdminRoleDto.RoleUpdateRequest.class
        );

        Set<ConstraintViolation<AdminRoleDto.RoleUpdateRequest>> tooManyViolations = validator.validate(tooManyRoles);
        Set<ConstraintViolation<AdminRoleDto.RoleUpdateRequest>> longNameViolations = validator.validate(longRoleName);

        assertThat(tooManyViolations)
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("roles");
        assertThat(longNameViolations)
                .extracting(violation -> violation.getPropertyPath().toString())
                .anySatisfy(path -> assertThat(path).startsWith("roles[0]"));
    }
}
