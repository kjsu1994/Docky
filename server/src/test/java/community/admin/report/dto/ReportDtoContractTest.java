package community.admin.report.dto;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ReportDtoContractTest {
    private final ObjectMapper objectMapper = new ObjectMapper()
            .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void createRequestAcceptsSnakeCaseAndLegacyCamelFields() throws Exception {
        ReportDto.CreateRequest snakeCase = objectMapper.readValue(
                "{\"target_type\":\"BOARD\",\"target_id\":7,\"reason\":\"스팸\"}",
                ReportDto.CreateRequest.class
        );
        ReportDto.CreateRequest legacyCamel = objectMapper.readValue(
                "{\"targetType\":\"COMMENT\",\"targetId\":8,\"reason\":\"욕설\"}",
                ReportDto.CreateRequest.class
        );

        assertThat(snakeCase.getTargetType()).isEqualTo("BOARD");
        assertThat(snakeCase.getTargetId()).isEqualTo(7L);
        assertThat(legacyCamel.getTargetType()).isEqualTo("COMMENT");
        assertThat(legacyCamel.getTargetId()).isEqualTo(8L);
    }

    @Test
    void createRequestSerializesTargetFieldsAsSnakeCase() throws Exception {
        ReportDto.CreateRequest request = new ReportDto.CreateRequest();
        request.setTargetType("BOARD");
        request.setTargetId(7L);
        request.setReason("스팸");

        String json = objectMapper.writeValueAsString(request);

        assertThat(json).contains("\"target_type\":\"BOARD\"");
        assertThat(json).contains("\"target_id\":7");
        assertThat(json).doesNotContain("targetType");
        assertThat(json).doesNotContain("targetId");
    }

    @Test
    void createRequestValidatesReasonAndDetailLengths() {
        ReportDto.CreateRequest request = new ReportDto.CreateRequest();
        request.setTargetType("BOARD");
        request.setTargetId(7L);
        request.setReason("a".repeat(121));
        request.setDetail("b".repeat(2001));

        Set<ConstraintViolation<ReportDto.CreateRequest>> violations = validator.validate(request);

        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .contains("신고 사유는 120자 이하로 입력해주세요.", "상세 내용은 2,000자 이하로 입력해주세요.");
    }
}
