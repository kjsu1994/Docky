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
        @JsonProperty("target_type")
        @JsonAlias("targetType")
        @NotBlank(message = "신고 대상 유형을 입력해주세요.")
        private String targetType;

        @JsonProperty("target_id")
        @JsonAlias("targetId")
        @NotNull(message = "신고 대상 식별자를 입력해주세요.")
        @Positive(message = "신고 대상 식별자가 올바르지 않습니다.")
        private Long targetId;

        @NotBlank(message = "신고 사유를 입력해주세요.")
        @Size(max = 120, message = "신고 사유는 120자 이하로 입력해주세요.")
        private String reason;

        @Size(max = 2000, message = "상세 내용은 2,000자 이하로 입력해주세요.")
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
