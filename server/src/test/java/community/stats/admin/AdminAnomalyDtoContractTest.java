package community.stats.admin;

import org.junit.jupiter.api.Test;

import javax.validation.ConstraintViolation;
import javax.validation.Validation;
import javax.validation.Validator;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AdminAnomalyDtoContractTest {
    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void incidentUpdateRequestValidatesTextLengths() {
        AdminAnomalyDto.IncidentUpdateRequest request = new AdminAnomalyDto.IncidentUpdateRequest();
        request.setIncidentStatus("REVIEWING");
        request.setAssignee("a".repeat(101));
        request.setNote("b".repeat(4001));

        Set<ConstraintViolation<AdminAnomalyDto.IncidentUpdateRequest>> violations = validator.validate(request);

        assertThat(violations).extracting(violation -> violation.getPropertyPath().toString())
                .contains("assignee", "note");
    }

    @Test
    void incidentActionRequestValidatesDescriptionAndBlockMinutes() {
        AdminAnomalyDto.IncidentActionRequest request = new AdminAnomalyDto.IncidentActionRequest();
        request.setActionType("BLOCK_QUEUE_USER");
        request.setDescription("a".repeat(1001));
        request.setBlockMinutes(1441);

        Set<ConstraintViolation<AdminAnomalyDto.IncidentActionRequest>> violations = validator.validate(request);

        assertThat(violations).extracting(violation -> violation.getPropertyPath().toString())
                .contains("description", "blockMinutes");
    }

    @Test
    void ruleUpsertRequestValidatesMetricAndHardLimit() {
        AdminAnomalyDto.RuleUpsertRequest request = new AdminAnomalyDto.RuleUpsertRequest();
        request.setMetric("m".repeat(101));
        request.setHardLimitPerMinute(0);
        request.setZScoreThreshold(3.0);

        Set<ConstraintViolation<AdminAnomalyDto.RuleUpsertRequest>> violations = validator.validate(request);

        assertThat(violations).extracting(violation -> violation.getPropertyPath().toString())
                .contains("metric", "hardLimitPerMinute");
    }
}
