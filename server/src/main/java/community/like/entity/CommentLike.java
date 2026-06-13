package community.like.entity;

import community.board.entity.Board;
import community.comment.entity.Comment;
import community.member.entity.Member;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;

import javax.persistence.*;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;

@Entity
@Table(uniqueConstraints = {
        @UniqueConstraint(
                name = "uk_comment_like_member_comment",
                columnNames = {"member_id", "comment_id"}
        )
})
@Getter @Setter
@RequiredArgsConstructor
public class CommentLike {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long commentLikeId;

    private boolean cLikeStatus;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id")
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "comment_id")
    private Comment comment;

    public boolean getCLikeStatus(){
        return cLikeStatus;
    }
}
