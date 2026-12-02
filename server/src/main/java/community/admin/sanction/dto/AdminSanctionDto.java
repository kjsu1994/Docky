package community.admin.sanction.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Email;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public class AdminSanctionDto {

    @Getter
    @NoArgsConstructor
    public static class CreateRequest {
        @JsonProperty("member_id")
        @JsonAlias("memberId")
        @NotNull
        @Positive
        private Long memberId;
        @NotBlank
        @Size(max = 500)
        private String reason;
        private Integer days;
    }

    @Getter
    @NoArgsConstructor
    public static class ReleaseRequest {
        @NotBlank
        @Size(max = 500)
        private String reason;

        @JsonProperty("notification_id")
        @JsonAlias("notificationId")
        @Positive
        private Long notificationId;
    }

    @Getter
    @AllArgsConstructor
    public static class ActiveInfoResponse {
        private Long sanctionId;
        private String reason;
        private LocalDateTime startsAt;
        private LocalDateTime endsAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class ReleaseRequestCreateRequest {
        @NotBlank
        @Email
        @Size(max = 100)
        private String email;

        @JsonProperty("request_reason")
        @JsonAlias("requestReason")
        @Size(max = 500)
        private String requestReason;
    }

    @Getter
    @AllArgsConstructor
    public static class ReleaseRequestCreateResponse {
        private boolean accepted;
        private String email;
        private LocalDateTime requestedAt;
        private String message;
    }

    @Getter
    @AllArgsConstructor
    public static class ReleaseRequestItemResponse {
        private Long notificationId;
        private Long sanctionId;
        private String memberEmail;
        private String sanctionReason;
        private String requestReason;
        private String rawMessage;
        private LocalDateTime createdAt;
    }

    @Getter
    @AllArgsConstructor
    public static class ReleaseRequestPageResponse {
        private List<ReleaseRequestItemResponse> items;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
    }

    @Getter
    @AllArgsConstructor
    public static class Response {
        private Long sanctionId;
        private Long memberId;
        private String memberEmail;
        private String sanctionType;
        private String sanctionStatus;
        private String reason;
        private LocalDateTime startsAt;
        private LocalDateTime endsAt;
        private String releaseReason;
        private String releasedByEmail;
        private LocalDateTime releasedAt;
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
}
