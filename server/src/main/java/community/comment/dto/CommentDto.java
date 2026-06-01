package community.comment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonAlias;
import community.member.dto.MemberDto;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.time.LocalDateTime;

public class CommentDto {
    @Setter @Getter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Post {
        @JsonProperty("comment_id")
        @JsonAlias("commentId")
        private Long commentId;

        @JsonProperty("board_id")
        @JsonAlias("boardId")
        @NotNull(message = "게시글 식별자를 입력해주세요.")
        @Positive(message = "게시글 식별자가 올바르지 않습니다.")
        private Long boardId;

        @NotBlank(message = "내용을 입력해주세요.")
        @Size(max = 2000, message = "댓글은 2,000자 이하로 입력해주세요.")
        private String contents;
    }

    @Setter @Getter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Patch {
        @JsonProperty("comment_id")
        @JsonAlias("commentId")
        private Long commentId;

        @NotBlank(message = "내용을 입력해주세요.")
        @Size(max = 2000, message = "댓글은 2,000자 이하로 입력해주세요.")
        private String contents;
    }

    @Setter @Getter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Response {
        @JsonProperty("comment_id")
        private Long commentId;
        @JsonProperty("member_id")
        private Long memberId;
        private String contents;
        @JsonProperty("like_count")
        private int likeCount;
        @JsonProperty("created_at")
        private LocalDateTime createdAt;
        @JsonProperty("modified_at")
        private LocalDateTime modifiedAt;
        private MemberDto.Response member;
    }

    @Setter @Getter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class InfoResponse {
        @JsonProperty("comment_id")
        private Long commentId;
        private String contents;
        @JsonProperty("like_count")
        private int likeCount;
        @JsonProperty("created_at")
        private LocalDateTime createdAt;
        @JsonProperty("modified_at")
        private LocalDateTime modifiedAt;
        private MemberDto.Response member;
        private int creatorLevel; //작성자 레벨
    }
}
