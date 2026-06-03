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
import javax.validation.constraints.Size;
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
        @Size(max = 100)
        private String email;

        @NotBlank(message = "이름을 입력해 주세요.")
        @Size(max = 50)
        private String name;

        @Pattern(regexp = "^010-\\d{3,4}-\\d{4}$", message = "휴대폰 번호는 010-0000-0000 형식으로 입력해 주세요.")
        private String phone;

        @Size(max = 200)
        private String address;

        @NotBlank(message = "비밀번호를 입력해 주세요.")
        @Pattern(regexp = "^[a-zA-Z0-9!@#\\$%\\^&*()_+\\-=]{8,30}$", message = "비밀번호는 영문, 숫자, !@#$%^&*()_+- 조합으로 8~30자만 사용할 수 있습니다.")
        private String password;
    }

    @Getter
    @AllArgsConstructor
    public static class Patch {
        private long memberId;

        @Size(max = 50)
        private String name;

        @Pattern(regexp = "^010-\\d{3,4}-\\d{4}$", message = "휴대폰 번호는 010으로 시작하고 010-0000-0000 형식이어야 합니다.")
        private String phone;

        @Size(max = 200)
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
    public static class ListResponse {
        @JsonProperty("member_id")
        private long memberId;
        private String email;
        private String name;
        private String profileUrl;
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
        @Size(max = 100)
        private String email;
    }

    @Getter
    @Setter
    public static class EmailVerificationConfirmRequest {
        @NotBlank
        @Email
        @Size(max = 100)
        private String email;

        @NotBlank
        @Pattern(regexp = "^\\d{6}$", message = "인증 코드는 숫자 6자리여야 합니다.")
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
