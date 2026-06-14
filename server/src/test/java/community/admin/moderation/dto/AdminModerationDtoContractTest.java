package community.admin.moderation.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;

class AdminModerationDtoContractTest {
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void batchUpdateRequestAcceptsSnakeCaseAndLegacyCamelHiddenFlag() throws Exception {
        AdminModerationDto.BatchUpdateHiddenRequest snakeCase = objectMapper.readValue(
                "{\"ids\":[1,2],\"hidden_yn\":true,\"reason\":\"policy\"}",
                AdminModerationDto.BatchUpdateHiddenRequest.class
        );
        AdminModerationDto.BatchUpdateHiddenRequest legacyCamel = objectMapper.readValue(
                "{\"ids\":[3],\"hiddenYn\":false,\"reason\":\"recover\"}",
                AdminModerationDto.BatchUpdateHiddenRequest.class
        );

        assertThat(snakeCase.getIds()).containsExactly(1L, 2L);
        assertThat(snakeCase.getHiddenYn()).isTrue();
        assertThat(legacyCamel.getIds()).containsExactly(3L);
        assertThat(legacyCamel.getHiddenYn()).isFalse();
    }

    @Test
    void batchUpdateRequestRejectsOversizedAndInvalidIdsBeforeServiceLogic() throws Exception {
        String oversizedIds = LongStream.rangeClosed(1, 51)
                .mapToObj(String::valueOf)
                .collect(Collectors.joining(","));
        AdminModerationDto.BatchUpdateHiddenRequest tooManyIds = objectMapper.readValue(
                "{\"ids\":[" + oversizedIds + "],\"hidden_yn\":true}",
                AdminModerationDto.BatchUpdateHiddenRequest.class
        );
        AdminModerationDto.BatchUpdateHiddenRequest invalidId = objectMapper.readValue(
                "{\"ids\":[0],\"hidden_yn\":true}",
                AdminModerationDto.BatchUpdateHiddenRequest.class
        );

        Set<ConstraintViolation<AdminModerationDto.BatchUpdateHiddenRequest>> tooManyViolations =
                validator.validate(tooManyIds);
        Set<ConstraintViolation<AdminModerationDto.BatchUpdateHiddenRequest>> invalidIdViolations =
                validator.validate(invalidId);

        assertThat(tooManyViolations)
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("ids");
        assertThat(invalidIdViolations)
                .extracting(violation -> violation.getPropertyPath().toString())
                .anySatisfy(path -> assertThat(path).startsWith("ids[0]"));
    }
}
