package community.admin.moderation.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotEmpty;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public class AdminModerationDto {

    @Getter
    @NoArgsConstructor
    public static class UpdateHiddenRequest {
        @JsonProperty("hidden_yn")
        @JsonAlias("hiddenYn")
        @NotNull
        private Boolean hiddenYn;
        @Size(max = 500)
        private String reason;
    }

    @Getter
    @NoArgsConstructor
    public static class BatchUpdateHiddenRequest {
        @NotNull
        @NotEmpty
        @Size(max = 50)
        private List<@NotNull @Positive Long> ids;
        @JsonProperty("hidden_yn")
        @JsonAlias("hiddenYn")
        @NotNull
        private Boolean hiddenYn;
        @Size(max = 500)
        private String reason;
    }

    @Getter
    @AllArgsConstructor
    public static class BatchUpdateHiddenResponse {
        private int totalRequested;
        private int processedCount;
        private List<Long> failedIds;
    }

    @Getter
    @AllArgsConstructor
    public static class BoardItemResponse {
        private Long boardId;
        private String title;
        private String boardCreator;
        private boolean hiddenYn;
        private String moderatedBy;
        private LocalDateTime moderatedAt;
        private String moderateReason;
        private LocalDateTime createdAt;
    }

    @Getter
    @AllArgsConstructor
    public static class CommentItemResponse {
        private Long commentId;
        private Long boardId;
        private String contents;
        private String writerName;
        private boolean hiddenYn;
        private String moderatedBy;
        private LocalDateTime moderatedAt;
        private String moderateReason;
        private LocalDateTime createdAt;
    }

    @Getter
    @AllArgsConstructor
    public static class PageResponse<T> {
        private List<T> items;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
    }
}
