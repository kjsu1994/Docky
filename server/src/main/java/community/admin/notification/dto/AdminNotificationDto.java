package community.admin.notification.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

public class AdminNotificationDto {

    @Getter
    @AllArgsConstructor
    public static class Response {
        private Long notificationId;
        private String notificationType;
        private String severity;
        private String title;
        private String message;
        private String linkUrl;
        private String payloadJson;
        private boolean readYn;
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
        private long unreadCount;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class MarkReadRequest {
        @JsonProperty("read_yn")
        @JsonAlias("readYn")
        private Boolean readYn = true;
    }
}
