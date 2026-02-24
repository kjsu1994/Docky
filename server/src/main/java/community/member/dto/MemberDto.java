package community.member.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import community.member.entity.Member;
import lombok.*;

import javax.sound.midi.Patch;
import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import java.util.List;

public class MemberDto {
    @Getter
    @Setter
    @RequiredArgsConstructor
    @AllArgsConstructor
    @ToString
    public static class Post{
        @NotBlank
        @Email
        private String email;

        @NotBlank(message = "?ъ슜???대쫫? 怨듬갚???꾨땲?ъ빞 ?⑸땲??")
        private String name;

        @Pattern(regexp = "^010-\\d{3,4}-\\d{4}$",
                message = "?대???踰덊샇??010?쇰줈 ?쒖옉?섎뒗 11?먮━ ?レ옄? '-'濡?援ъ꽦?섏뼱???⑸땲??")
        private String phone;

        @NotBlank(message = "?⑥뒪?뚮뱶瑜??낅젰??二쇱꽭??理쒖냼 8??理쒕? 30??")
        @Pattern(regexp = "^[a-zA-Z0-9!@#\\$%\\^&*()_+\\-=]{8,30}$", message = "Password allows 8-30 chars: letters, numbers, and !@#$%^&*()_+-=")
        private String password;
    }

    @Getter
    @AllArgsConstructor
    public static class Patch {
        private  long memberId;

        private String name;

        @Pattern(regexp = "^010-\\d{3,4}-\\d{4}$",
                message = "Phone must start with 010 and follow 010-0000-0000 format")
        private String phone;

        private String password;

        private Member.MemberStatus memberStatus;

        public void setMemberId(long memberId){
            this.memberId=memberId;
        }
    }

    @AllArgsConstructor
    @Getter
    public static class Response{
        @JsonProperty("member_id")
        private long memberId;
        private String email;
        private String name;
        private String phone;
        private String point;
        private String treeCount;
        private String profileUrl;
        @JsonProperty("member_status")
        private Member.MemberStatus memberStatus;
//        private List<String> roles; //role??user??濾????????밸븶??????쇨덧??
        @JsonProperty("auth_provider")
        private Member.AuthProvider authProvider;
        private LevelDto levelDto;
        public String getMemberStatus(){
            return memberStatus.getStatus();
        }
    }

    @AllArgsConstructor
    @Getter
    public static class donationRanks{ //??????? ????Response
        private String name;
        private String treeCount;
    }
    @AllArgsConstructor
    @Getter
    public static class userProfile{ //??β뼯援?????猷몄?? ????リ옇??뙴???곗뒭????????? ?????밸븶?ⓥ뮧???
        private String profileUrl;
    }


    @AllArgsConstructor
    @Getter
    public static class EmailCheckResponse {
        private String email;
        private boolean available;
        private boolean duplicated;
    }

}
