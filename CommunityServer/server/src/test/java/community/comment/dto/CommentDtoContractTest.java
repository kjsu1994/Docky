package community.comment.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CommentDtoContractTest {
    private final ObjectMapper objectMapper = new ObjectMapper()
            .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void postAcceptsSnakeCaseBoardIdAndLegacyCamelAlias() throws Exception {
        CommentDto.Post snakeCase = objectMapper.readValue(
                "{\"board_id\":7,\"contents\":\"hello\"}",
                CommentDto.Post.class
        );
        CommentDto.Post legacyCamel = objectMapper.readValue(
                "{\"boardId\":8,\"contents\":\"legacy\"}",
                CommentDto.Post.class
        );

        assertThat(snakeCase.getBoardId()).isEqualTo(7L);
        assertThat(legacyCamel.getBoardId()).isEqualTo(8L);
    }

    @Test
    void postSerializesBoardIdAsSnakeCase() throws Exception {
        String json = objectMapper.writeValueAsString(new CommentDto.Post(null, 9L, "hello"));

        assertThat(json).contains("\"board_id\":9");
        assertThat(json).doesNotContain("boardId");
    }

    @Test
    void postRequiresPositiveBoardId() {
        Set<ConstraintViolation<CommentDto.Post>> violations = validator.validate(
                new CommentDto.Post(null, 0L, "hello")
        );

        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .contains("게시글 식별자가 올바르지 않습니다.");
    }

    @Test
    void postRejectsTooLongContents() {
        Set<ConstraintViolation<CommentDto.Post>> violations = validator.validate(
                new CommentDto.Post(null, 7L, "a".repeat(2001))
        );

        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .contains("댓글은 2,000자 이하로 입력해주세요.");
    }

    @Test
    void patchRejectsTooLongContents() {
        Set<ConstraintViolation<CommentDto.Patch>> violations = validator.validate(
                new CommentDto.Patch(10L, "a".repeat(2001))
        );

        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .contains("댓글은 2,000자 이하로 입력해주세요.");
    }
}
