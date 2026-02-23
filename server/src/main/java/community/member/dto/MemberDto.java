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

        @NotBlank(message = "사용자 이름은 공백이 아니여야 합니다.")
        private String name;

        @Pattern(regexp = "^010-\\d{3,4}-\\d{4}$",
                message = "휴대폰 번호는 010으로 시작하는 11자리 숫자와 '-'로 구성되어야 합니다.")
        private String phone;

        @NotBlank(message = "패스워드를 입력해 주세요(최소 8자 최대 30자)")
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
//        private List<String> roles; //role??user??椰???????썹땟?????ㅼ굡??
        private LevelDto levelDto;
        public String getMemberStatus(){
            return memberStatus.getStatus();
        }
    }

    @AllArgsConstructor
    @Getter
    public static class donationRanks{ //???뚯??? ????Response
        private String name;
        private String treeCount;
    }
    @AllArgsConstructor
    @Getter
    public static class userProfile{ //?嚥▲굧?????룸쮤? ???疫꿸퉭猷??됰슦????????? ????썹땟怨⒲뀋??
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
