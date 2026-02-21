package community.admin.sanction.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Positive;
import java.time.LocalDateTime;
import java.util.List;

public class AdminSanctionDto {

    @Getter
    @NoArgsConstructor
    public static class CreateRequest {
        @Positive
        private Long memberId;
        @NotBlank
        private String reason;
        private Integer days;
    }

    @Getter
    @NoArgsConstructor
    public static class ReleaseRequest {
        private String reason;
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
