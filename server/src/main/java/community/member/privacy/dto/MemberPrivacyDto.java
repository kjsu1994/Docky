package community.member.privacy.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.List;

public class MemberPrivacyDto {
    @Getter
    @AllArgsConstructor
    public static class SummaryResponse {
        private LocalDateTime generatedAt;
        private List<ConsentResponse> consents;
        private List<RetentionPolicyItem> retentionPolicy;
        private List<String> exportIncludes;
    }

    @Getter
    @AllArgsConstructor
    public static class ConsentResponse {
        private String consentType;
        private String label;
        private boolean required;
        private boolean granted;
        private String source;
        private LocalDateTime updatedAt;
    }

    @Getter
    @AllArgsConstructor
    public static class RetentionPolicyItem {
        private String title;
        private String period;
        private String description;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class ConsentUpdateRequest {
        @JsonProperty("consent_type")
        @NotBlank
        private String consentType;

        @NotNull
        private Boolean granted;
    }

    @Getter
    @AllArgsConstructor
    public static class ConsentUpdateResponse {
        private ConsentResponse consent;
    }

    @Getter
    @AllArgsConstructor
    public static class ExportResponse {
        private LocalDateTime exportedAt;
        private ProfileExport profile;
        private List<ConsentResponse> consents;
        private ContentExport content;
        private List<RetentionPolicyItem> retentionPolicy;
    }

    @Getter
    @AllArgsConstructor
    public static class ProfileExport {
        private long memberId;
        private String email;
        private String name;
        private String phone;
        private String address;
        private String memberStatus;
        private String authProvider;
        private int point;
        private int boardCount;
        private int commentCount;
        private LocalDateTime createdAt;
        private LocalDateTime modifiedAt;
    }

    @Getter
    @AllArgsConstructor
    public static class ContentExport {
        private List<BoardExport> boards;
        private List<CommentExport> comments;
        private int exportLimit;
        private boolean truncated;
    }

    @Getter
    @AllArgsConstructor
    public static class BoardExport {
        private Long boardId;
        private String kindOfBoard;
        private String title;
        private String contents;
        private boolean hidden;
        private int likeCount;
        private int viewCount;
        private LocalDateTime createdAt;
        private LocalDateTime modifiedAt;
    }

    @Getter
    @AllArgsConstructor
    public static class CommentExport {
        private Long commentId;
        private Long boardId;
        private String contents;
        private boolean hidden;
        private int likeCount;
        private LocalDateTime createdAt;
        private LocalDateTime modifiedAt;
    }
}
