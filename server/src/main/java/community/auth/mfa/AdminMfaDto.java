package community.auth.mfa;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;

public class AdminMfaDto {
    @Getter
    @AllArgsConstructor
    public static class StatusResponse {
        private boolean required;
        private boolean verified;
        @JsonProperty("ttl_seconds")
        private long ttlSeconds;
    }

    @Getter
    @AllArgsConstructor
    public static class SendResponse {
        private boolean sent;
        @JsonProperty("expires_in_seconds")
        private long expiresInSeconds;
    }

    @Getter
    @Setter
    public static class ConfirmRequest {
        @NotBlank
        @Pattern(regexp = "^\\d{6}$")
        private String code;
    }

    @Getter
    @AllArgsConstructor
    public static class ConfirmResponse {
        private boolean verified;
        @JsonProperty("ttl_seconds")
        private long ttlSeconds;
    }
}
