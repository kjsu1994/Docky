package community.stats.admin;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public class AdminAnomalyDto {

    @Getter
    @AllArgsConstructor
    public static class IncidentResponse {
        private Long incidentId;
        private String metric;
        private String actorId;
        private long eventCount;
        private double zScore;
        private long hardLimitPerMinute;
        private boolean limitExceeded;
        private boolean zScoreExceeded;
        private String incidentStatus;
        private String assignee;
        private String note;
        private String actionTaken;
        private LocalDateTime resolvedAt;
        private LocalDateTime createdAt;
        private LocalDateTime modifiedAt;
    }

    @Getter
    @AllArgsConstructor
    public static class IncidentListResponse {
        private List<IncidentResponse> items;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
    }

    @Getter
    @AllArgsConstructor
    public static class ActionLogResponse {
        private Long actionLogId;
        private String actionType;
        private String actor;
        private String description;
        private LocalDateTime createdAt;
    }

    @Getter
    @AllArgsConstructor
    public static class IncidentDetailResponse {
        private IncidentResponse incident;
        private List<ActionLogResponse> actions;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class IncidentUpdateRequest {
        @JsonProperty("incident_status")
        @JsonAlias("incidentStatus")
        @Size(max = 30)
        private String incidentStatus;
        @Size(max = 100)
        private String assignee;
        @Size(max = 4000)
        private String note;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class IncidentActionRequest {
        @JsonProperty("action_type")
        @JsonAlias("actionType")
        @NotBlank
        private String actionType;
        @Size(max = 1000)
        private String description;
        @JsonProperty("block_minutes")
        @JsonAlias("blockMinutes")
        @Min(1)
        @Max(1440)
        private Integer blockMinutes;
    }

    @Getter
    @AllArgsConstructor
    public static class KpiResponse {
        private long totalIncidents;
        private long newCount;
        private long reviewingCount;
        private long resolvedCount;
        private long falsePositiveCount;
        private double avgResolveMinutes;
        private double recurrenceRate;
        private int windowDays;
    }

    @Getter
    @AllArgsConstructor
    public static class RuleResponse {
        private Long ruleId;
        private String metric;
        private long hardLimitPerMinute;
        private double zScoreThreshold;
        private boolean enabled;
        private String updatedBy;
        private LocalDateTime updatedAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class RuleUpsertRequest {
        @NotBlank
        @Size(max = 100)
        private String metric;
        @JsonProperty("hard_limit_per_minute")
        @JsonAlias("hardLimitPerMinute")
        @Min(1)
        private long hardLimitPerMinute;
        @JsonProperty("z_score_threshold")
        @JsonAlias("zScoreThreshold")
        @NotNull
        private Double zScoreThreshold;
        private boolean enabled = true;
    }
}
