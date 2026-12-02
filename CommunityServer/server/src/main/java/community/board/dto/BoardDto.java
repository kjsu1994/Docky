package community.board.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import community.board.entity.UploadFile;
import community.comment.dto.CommentDto;
import community.member.dto.LevelDto;
import community.member.dto.MemberDto;
import lombok.*;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;

public class BoardDto {
    public static final int TITLE_MAX_LENGTH = 100;
    public static final int CONTENTS_MAX_LENGTH = 100_000;

    @Getter @Setter //@ModelAttribute 사용하기위함
    @NoArgsConstructor //@ModelAttribute 사용하기위함
    @ToString
    public static class Post {
        @NotBlank(message = "제목을 작성해주세요")
        @Size(max = TITLE_MAX_LENGTH, message = "100자 이내로 작성해 주세요.")
        private String title;
        //        @NotBlank(message = "내용은 공백이 아니어야 합니다.")
        @Size(max = CONTENTS_MAX_LENGTH, message = "100,000자 이내로 작성해주세요.")
        private String contents;
        public Post(String title, String contents) {
            this.title = title;
            this.contents = contents;
        }
    }

    @Getter @Setter
    @RequiredArgsConstructor
    @ToString
    public static class Patch {
        private Long questionId;
        @NotBlank(message = "제목을 작성해주세요")
        @Size(max = TITLE_MAX_LENGTH, message = "100자 이내로 작성해 주세요.")
        private String title;

        @Size(max = CONTENTS_MAX_LENGTH, message = "100,000자 이내로 작성해주세요.")
        @NotBlank(message = "내용은 공백이 아니어야 합니다.")
        private String contents;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class TotalPageResponse { //Post, Patch
        @JsonProperty("board_id")
        private Long boardId;
        private String title;
        private String contents;
        @JsonProperty("like_count")
        private int likeCount;
        @JsonProperty("view_count")
        private int viewCount;
        private String delegateImagePath;
        private MemberDto.Response member;
        private List<UploadDto> uploadDto;
        @JsonProperty("created_at")
        private LocalDateTime createdAt;
        @JsonProperty("modified_at")
        private LocalDateTime modifiedAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class TotalPageListResponse { //전체조회 및 검색
        @JsonProperty("board_id")
        private Long boardId;
        private String KindOfBoard; //게시글 종류로 공지사항 구분
        private String title;
        private String contents;
        private String boardCreator; //게시글 작성자
        private String creatorLevel; //작성자 레벨정보
        private MemberDto.userProfile member; //board 엔티티 매핑이름과 동일하게 맞춰야함
        @JsonProperty("like_count")
        private int likeCount;
        @JsonProperty("view_count")
        private int viewCount;
        private String delegateImagePath;
        @JsonProperty("created_at")
        private LocalDateTime createdAt;
        @JsonProperty("modified_at")
        private LocalDateTime modifiedAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class DetailPageResponse { //단건조회, 댓글 포함
        @JsonProperty("board_id")
        private Long boardId;
        private String title;
        private String contents;
        @JsonProperty("like_count")
        private int likeCount;
        @JsonProperty("view_count")
        private int viewCount;
        private MemberDto.Response member;
        private int creatorLevel; //작성자 레벨
        private List<UploadDto> uploadDto;
        //26.02.12 http://localhost:8080/boards/65 500에러 개선 별도의 API로 호출
//        private List<CommentDto.InfoResponse> comments;
        @JsonProperty("created_at")
        private LocalDateTime createdAt;
        @JsonProperty("modified_at")
        private LocalDateTime modifiedAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class RankResponse { //랭킹 및 좋아요 조회
        @JsonProperty("board_id")
        private Long boardId;
        private String title;
        @JsonProperty("like_count")
        private int likeCount;
        @JsonProperty("view_count")
        private int viewCount;
    }
}
