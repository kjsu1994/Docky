package community.admin.audit.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

public class AdminAuditDto {

    @Getter
    @AllArgsConstructor
    public static class ItemResponse {
        private String auditType;
        private String actionType;
        private String actor;
        private String summary;
        private String detail;
        private LocalDateTime createdAt;
    }

    @Getter
    @AllArgsConstructor
    public static class PageResponse {
        private List<ItemResponse> items;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
    }
}
