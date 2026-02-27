package community.admin.report.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public class ReportDto {

    @Getter
    @Setter
    @NoArgsConstructor
    public static class CreateRequest {
        @NotBlank
        private String targetType;

        @NotNull
        @Positive
        private Long targetId;

        @NotBlank
        @Size(max = 120)
        private String reason;

        @Size(max = 2000)
        private String detail;
    }

    @Getter
    @AllArgsConstructor
    public static class Response {
        private Long reportId;
        private Long reporterMemberId;
        private String targetType;
        private Long targetId;
        private String reason;
        private String detail;
        private String reportStatus;
        private String adminNote;
        private String handledBy;
        private LocalDateTime handledAt;
        private LocalDateTime createdAt;
    }

    @Getter
    @AllArgsConstructor
    public static class PageResponse {
        private List<Response> items;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class AdminUpdateRequest {
        @JsonProperty("report_status")
        @JsonAlias("reportStatus")
        @NotBlank
        private String reportStatus;

        @JsonProperty("admin_note")
        @JsonAlias("adminNote")
        @Size(max = 2000)
        private String adminNote;
    }
}
