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
import java.util.List;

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
        @JsonProperty("password_reset_required")
        private boolean passwordResetRequired;
        @JsonProperty("temporary_password_expires_at")
        private LocalDateTime temporaryPasswordExpiresAt;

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

    @Getter
    @Setter
    public static class FindIdRequest {
        @NotBlank
        @Size(max = 50)
        private String name;

        @NotBlank
        @Pattern(regexp = "^010-\\d{3,4}-\\d{4}$", message = "?대???踰덊샇??010-0000-0000 ?뺤떇?쇰줈 ?낅젰??二쇱꽭??")
        private String phone;
    }

    @Getter
    @AllArgsConstructor
    public static class FindIdResponse {
        private boolean accepted;
        private List<String> maskedEmails;
        private String message;
    }

    @Getter
    @Setter
    public static class PasswordResetSendRequest {
        @NotBlank
        @Email
        @Size(max = 100)
        private String email;
    }

    @Getter
    @Setter
    public static class PasswordResetConfirmRequest {
        @NotBlank
        @Email
        @Size(max = 100)
        private String email;

        @NotBlank
        @Pattern(regexp = "^\\d{6}$", message = "?몄쬆 肄붾뱶???レ옄 6?먮━?ъ빞 ?⑸땲??")
        private String code;
    }

    @Getter
    @Setter
    public static class TemporaryPasswordIssueRequest {
        @NotBlank
        @Email
        @Size(max = 100)
        private String email;
    }

    @Getter
    @AllArgsConstructor
    public static class AccountRecoveryAcceptedResponse {
        private boolean accepted;
        private String message;
    }

    @Getter
    @AllArgsConstructor
    public static class PasswordResetConfirmResponse {
        private boolean verified;
        private LocalDateTime verifiedAt;
        private String message;
    }

    @Getter
    @AllArgsConstructor
    public static class TemporaryPasswordIssueResponse {
        private boolean issued;
        private LocalDateTime temporaryPasswordExpiresAt;
        private String message;
    }

    @Getter
    @Setter
    public static class RequiredPasswordChangeRequest {
        @NotBlank
        private String currentPassword;

        @NotBlank(message = "鍮꾨?踰덊샇瑜??낅젰??二쇱꽭??")
        @Pattern(regexp = "^[a-zA-Z0-9!@#\\$%\\^&*()_+\\-=]{8,30}$", message = "鍮꾨?踰덊샇???곷Ц, ?レ옄, !@#$%^&*()_+- 議고빀?쇰줈 8~30?먮쭔 ?ъ슜?????덉뒿?덈떎.")
        private String newPassword;
    }

    @Getter
    @AllArgsConstructor
    public static class RequiredPasswordChangeResponse {
        private boolean changed;
        private String message;
    }
}
