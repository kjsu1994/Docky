package community.streaming.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import community.streaming.entity.StreamingVideo;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class StreamingVideoDto {

    @Getter
    @Setter
    @NoArgsConstructor
    public static class Response {
        private Long videoId;
        private String title;
        private String description;
        private String status;
        private String sourceExtension;
        private String contentType;
        private Long fileSize;
        private Long durationSeconds;
        private String thumbnailUrl;
        private String playlistUrl;
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private String failureReason;
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private String createdByName;
        private LocalDateTime createdAt;
        private LocalDateTime modifiedAt;
    }

    public static class ListResponse {
        @Getter
        private List<Response> items;
        @Getter
        private int page;
        @Getter
        private int size;
        @Getter
        private long totalElements;
        @Getter
        private int totalPages;

        public ListResponse(List<Response> items) {
            this(items, 1, items == null ? 0 : items.size(), items == null ? 0 : items.size(), 1);
        }

        public ListResponse(List<Response> items, int page, int size, long totalElements, int totalPages) {
            this.items = items;
            this.page = page;
            this.size = size;
            this.totalElements = totalElements;
            this.totalPages = totalPages;
        }
    }

    @Getter
    @Builder
    public static class PlayResponse {
        private Long videoId;
        private String title;
        private String playlistUrl;
        private String thumbnailUrl;
        private Long durationSeconds;
        private String status;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class CreateRequest {
        @NotBlank
        @Size(max = 200)
        private String title;
        @Size(max = 1000)
        private String description;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class DirectUploadRequest {
        @Size(max = 200)
        private String title;
        @Size(max = 1000)
        private String description;
        @NotBlank
        @Size(max = 255)
        private String fileName;
        @Size(max = 255)
        private String contentType;
        @Positive
        private Long fileSize;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class DirectUploadCompleteRequest {
        @NotBlank
        @Size(max = 1000)
        private String objectKey;
        @Size(max = 200)
        private String title;
        @Size(max = 1000)
        private String description;
        @NotBlank
        @Size(max = 255)
        private String fileName;
        @Size(max = 255)
        private String contentType;
        @Positive
        private Long fileSize;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class DirectUploadResponse {
        private String uploadUrl;
        private String method;
        private String objectKey;
        private LocalDateTime expiresAt;
        private Long maxBytes;
        private Map<String, String> headers;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class InboxItemResponse {
        private String fileName;
        private String title;
        private String sourceExtension;
        private Long fileSize;
        private LocalDateTime modifiedAt;
        private boolean ready;
        @JsonInclude(JsonInclude.Include.NON_NULL)
        private String blockedReason;
    }

    @Getter
    @AllArgsConstructor
    public static class InboxListResponse {
        private List<InboxItemResponse> items;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class InboxImportRequest {
        @Size(max = 8)
        private List<String> fileNames;
        @Size(max = 1000)
        private String description;
    }

    public static Response fromEntity(StreamingVideo video, boolean includeFailureReason) {
        Response response = new Response();
        response.setVideoId(video.getVideoId());
        response.setTitle(video.getTitle());
        response.setDescription(video.getDescription());
        response.setStatus(video.getStatus().name());
        response.setSourceExtension(video.getSourceExtension());
        response.setContentType(video.getContentType());
        response.setFileSize(video.getFileSize());
        response.setDurationSeconds(video.getDurationSeconds());
        response.setThumbnailUrl(video.getThumbnailPath() == null ? null : "/api/streaming/videos/" + video.getVideoId() + "/thumbnail");
        response.setPlaylistUrl(video.getPlaylistPath() == null ? null : "/api/streaming/videos/" + video.getVideoId() + "/hls/index.m3u8");
        response.setFailureReason(includeFailureReason ? video.getFailureReason() : null);
        response.setCreatedByName(video.getCreatedBy() == null ? null : video.getCreatedBy().getName());
        response.setCreatedAt(video.getCreatedAt());
        response.setModifiedAt(video.getModifiedAt());
        return response;
    }

    public static InboxItemResponse fromInboxFile(community.streaming.service.StreamingStorageService.InboxFileItem item) {
        InboxItemResponse response = new InboxItemResponse();
        response.setFileName(item.getFileName());
        response.setTitle(item.getTitle());
        response.setSourceExtension(item.getSourceExtension());
        response.setFileSize(item.getFileSize());
        response.setModifiedAt(item.getModifiedAt());
        response.setReady(item.isReady());
        response.setBlockedReason(item.getBlockedReason());
        return response;
    }
}
