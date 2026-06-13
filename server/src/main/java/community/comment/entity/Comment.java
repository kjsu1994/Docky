package community.comment.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnore;
import community.board.entity.Board;
import community.config.AuditingFields;
import community.member.entity.Member;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import javax.persistence.*;
import java.time.LocalDateTime;

@Getter @Setter
@RequiredArgsConstructor
@Entity
@Table(
        name = "BOARD_COMMENT",
        indexes = {
                @Index(
                        name = "idx_comment_board_hid_id",
                        columnList = "board_id, hiddenYn, commentId"
                ),
                @Index(
                        name = "idx_comment_hid_created",
                        columnList = "hiddenYn, createdAt, commentId"
                ),
                @Index(
                        name = "idx_comment_created_id",
                        columnList = "createdAt, commentId"
                ),
                @Index(
                        name = "idx_comment_member_created",
                        columnList = "member_id, createdAt, commentId"
                )
        }
)  //2026.02.10 예약어 방지
public class Comment extends AuditingFields {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long commentId;
    //오라클 설정과 충돌해결 26.02.12
    @Column(nullable = false, length = 2000)
    private String contents;
    @Column(nullable = false)
    private int likeCount;
    private int creatorLevel; //작성자 레벨
    @Column(nullable = false)
    private boolean hiddenYn = false;
    @Column(length = 100)
    private String moderatedBy;
    private LocalDateTime moderatedAt;
    @Column(length = 500)
    private String moderateReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id")
    @JsonBackReference
    private Member member;
    @JsonIgnore // 순환참조 방지
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "board_id")
    private Board board;

}
