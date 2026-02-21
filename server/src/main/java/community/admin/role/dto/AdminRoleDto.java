package community.admin.role.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import javax.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public class AdminRoleDto {

    @Getter
    @NoArgsConstructor
    public static class RoleUpdateRequest {
        private List<String> roles;

        @Size(max = 300)
        private String reason;
    }

    @Getter
    @AllArgsConstructor
    public static class RoleMemberResponse {
        private Long memberId;
        private String email;
        private String name;
        private String memberStatus;
        private List<String> roles;
    }

    @Getter
    @AllArgsConstructor
    public static class RoleMemberPageResponse {
        private List<RoleMemberResponse> items;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
    }

    @Getter
    @AllArgsConstructor
    public static class RoleUpdateResponse {
        private Long memberId;
        private String email;
        private List<String> beforeRoles;
        private List<String> afterRoles;
        private String reason;
        private String changedBy;
        private LocalDateTime changedAt;
    }

    @Getter
    @AllArgsConstructor
    public static class RoleAuditResponse {
        private Long roleAuditId;
        private Long targetMemberId;
        private String targetEmail;
        private String beforeRoles;
        private String afterRoles;
        private String changeReason;
        private Long changedByMemberId;
        private String changedByEmail;
        private LocalDateTime createdAt;
    }

    @Getter
    @AllArgsConstructor
    public static class RoleAuditPageResponse {
        private List<RoleAuditResponse> items;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
    }
}
