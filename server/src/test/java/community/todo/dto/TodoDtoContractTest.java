package community.todo.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TodoDtoContractTest {
    private final ObjectMapper objectMapper = new ObjectMapper()
            .findAndRegisterModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void postAcceptsSnakeCaseAndLegacyCamelDateFields() throws Exception {
        TodoDto.Post snakeCase = objectMapper.readValue(
                "{\"title\":\"물 주기\",\"due_date\":\"2026-06-02\"}",
                TodoDto.Post.class
        );
        TodoDto.Post legacyCamel = objectMapper.readValue(
                "{\"title\":\"분리수거\",\"dueDate\":\"2026-06-03\"}",
                TodoDto.Post.class
        );

        assertThat(snakeCase.getDueDate()).hasToString("2026-06-02");
        assertThat(legacyCamel.getDueDate()).hasToString("2026-06-03");
    }

    @Test
    void patchAcceptsSnakeCaseAndLegacyCamelDateFields() throws Exception {
        TodoDto.Patch snakeCase = objectMapper.readValue(
                "{\"due_date\":\"2026-06-02\"}",
                TodoDto.Patch.class
        );
        TodoDto.Patch legacyCamel = objectMapper.readValue(
                "{\"dueDate\":\"2026-06-03\"}",
                TodoDto.Patch.class
        );

        assertThat(snakeCase.getDueDate()).hasToString("2026-06-02");
        assertThat(legacyCamel.getDueDate()).hasToString("2026-06-03");
    }

    @Test
    void postSerializesDateAsSnakeCase() throws Exception {
        TodoDto.Post request = objectMapper.readValue(
                "{\"title\":\"물 주기\",\"dueDate\":\"2026-06-02\"}",
                TodoDto.Post.class
        );

        String json = objectMapper.writeValueAsString(request);

        assertThat(json).contains("\"due_date\":\"2026-06-02\"");
        assertThat(json).doesNotContain("dueDate");
    }

    @Test
    void postValidatesTitleLengthAndRequiredDueDate() {
        TodoDto.Post request = new TodoDto.Post();
        request.setTitle("a".repeat(201));

        Set<ConstraintViolation<TodoDto.Post>> violations = validator.validate(request);

        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .contains("할 일 제목은 200자 이하로 입력해주세요.", "할 일 날짜를 입력해주세요.");
    }
}
