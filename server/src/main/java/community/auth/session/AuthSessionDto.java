package community.auth.session;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

public class AuthSessionDto {
    @Getter
    @AllArgsConstructor
    public static class SessionResponse {
        @JsonProperty("session_id")
        private String sessionId;
        @JsonProperty("device_label")
        private String deviceLabel;
        @JsonProperty("current")
        private boolean current;
        @JsonProperty("remember")
        private boolean remember;
        @JsonProperty("created_at")
        private LocalDateTime createdAt;
        @JsonProperty("last_used_at")
        private LocalDateTime lastUsedAt;
        @JsonProperty("expires_at")
        private LocalDateTime expiresAt;
    }

    @Getter
    @AllArgsConstructor
    public static class SessionListResponse {
        private List<SessionResponse> sessions;
    }

    @Getter
    @AllArgsConstructor
    public static class SessionMutationResponse {
        private boolean changed;
        @JsonProperty("revoked_count")
        private int revokedCount;
    }
}
