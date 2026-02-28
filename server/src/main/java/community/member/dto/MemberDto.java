package community.member.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import community.member.entity.Member;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import java.time.LocalDateTime;

public class MemberDto {
    @Getter
    @Setter
    @RequiredArgsConstructor
    @AllArgsConstructor
    @ToString
    public static class Post {
        @NotBlank
        @Email
        private String email;

        @NotBlank(message = "Name is required")
        private String name;

        @Pattern(regexp = "^010-\\d{3,4}-\\d{4}$", message = "Phone must follow 010-0000-0000 format")
        private String phone;

        private String address;

        @NotBlank(message = "Password is required")
        @Pattern(regexp = "^[a-zA-Z0-9!@#\\$%\\^&*()_+\\-=]{8,30}$", message = "Password allows 8-30 chars: letters, numbers, and !@#$%^&*()_+-=")
        private String password;
    }

    @Getter
    @AllArgsConstructor
    public static class Patch {
        private long memberId;

        private String name;

        @Pattern(regexp = "^010-\\d{3,4}-\\d{4}$", message = "Phone must start with 010 and follow 010-0000-0000 format")
        private String phone;

        private String address;

        private String password;

        private Member.MemberStatus memberStatus;

        public void setMemberId(long memberId) {
            this.memberId = memberId;
        }
    }

    @AllArgsConstructor
    @Getter
    public static class Response {
        @JsonProperty("member_id")
        private long memberId;
        private String email;
        private String name;
        private String phone;
        private String address;
        private String point;
        private String treeCount;
        private String profileUrl;
        @JsonProperty("member_status")
        private Member.MemberStatus memberStatus;
        @JsonProperty("auth_provider")
        private Member.AuthProvider authProvider;
        private LevelDto levelDto;

        public String getMemberStatus() {
            return memberStatus.getStatus();
        }
    }

    @AllArgsConstructor
    @Getter
    public static class donationRanks {
        private String name;
        private String treeCount;
    }

    @AllArgsConstructor
    @Getter
    public static class userProfile {
        private String profileUrl;
    }

    @AllArgsConstructor
    @Getter
    public static class EmailCheckResponse {
        private String email;
        private boolean available;
        private boolean duplicated;
    }

    @Getter
    @Setter
    public static class EmailVerificationSendRequest {
        @NotBlank
        @Email
        private String email;
    }

    @Getter
    @Setter
    public static class EmailVerificationConfirmRequest {
        @NotBlank
        @Email
        private String email;

        @NotBlank
        @Pattern(regexp = "^\\d{6}$", message = "Verification code must be 6 digits")
        private String code;
    }

    @Getter
    @AllArgsConstructor
    public static class EmailVerificationSendResponse {
        private String email;
        private boolean verificationSent;
        private LocalDateTime expiresAt;
    }

    @Getter
    @AllArgsConstructor
    public static class EmailVerificationConfirmResponse {
        private String email;
        private boolean verified;
        private LocalDateTime verifiedAt;
    }
}
