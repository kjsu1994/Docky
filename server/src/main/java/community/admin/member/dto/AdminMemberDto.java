package community.admin.member.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.List;

public class AdminMemberDto {

    @Getter
    @Setter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class DetailResponse {
        private MemberInfo memberInfo;
        private List<BoardSummary> recentBoards;
        private List<CommentSummary> recentComments;
        private List<SanctionSummary> sanctions;
        private List<ReportSummary> receivedReports;
        private List<ReportSummary> madeReports;
    }

    @Getter
    @Setter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class MemberInfo {
        private Long memberId;
        private String email;
        private String name;
        private List<String> roles;
        private String memberStatus;
        private int point;
        private int treeCount;
        private int boardCount;
        private int commentCount;
        private LocalDateTime createdAt;
        private Integer level;
        private Integer totalExp;
    }

    @Getter
    @Setter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class BoardSummary {
        private Long boardId;
        private String title;
        private boolean hiddenYn;
        private LocalDateTime createdAt;
    }

    @Getter
    @Setter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class CommentSummary {
        private Long commentId;
        private Long boardId;
        private String contents;
        private boolean hiddenYn;
        private LocalDateTime createdAt;
    }

    @Getter
    @Setter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class SanctionSummary {
        private Long sanctionId;
        private String sanctionStatus;
        private String reason;
        private LocalDateTime startsAt;
        private LocalDateTime endsAt;
        private LocalDateTime createdAt;
    }

    @Getter
    @Setter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class ReportSummary {
        private Long reportId;
        private String targetType;
        private Long targetId;
        private String reason;
        private String reportStatus;
        private LocalDateTime createdAt;
    }

    @Getter
    @Setter
    @AllArgsConstructor
    @NoArgsConstructor
    public static class LevelAdjustRequest {
        @NotNull
        private Integer deltaExp;
        private String reason;
    }
}
