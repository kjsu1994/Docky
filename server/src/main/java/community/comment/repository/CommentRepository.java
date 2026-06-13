package community.comment.repository;

import community.comment.entity.Comment;
import community.common.projection.DailyCountProjection;
import community.member.entity.Member;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import javax.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {
    // 게시글 기준 댓글 목록 조회
    @Query("select c from Comment c " +
            "where c.board.boardId = :boardId " +
            "and c.board.hiddenYn = false " +
            "and c.hiddenYn = false")
    @EntityGraph(attributePaths = "member")
    Page<Comment> findVisibleByBoardId(@Param("boardId") Long boardId, Pageable pageable);

    @EntityGraph(attributePaths = {"board", "member"})
    Page<Comment> findByHiddenYnOrderByCreatedAtDescCommentIdDesc(boolean hiddenYn, Pageable pageable);
    @EntityGraph(attributePaths = {"board", "member"})
    Page<Comment> findAllByOrderByCreatedAtDescCommentIdDesc(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Comment c " +
            "where c.commentId = :commentId " +
            "and c.hiddenYn = false " +
            "and c.board.hiddenYn = false")
    Optional<Comment> findVisibleByCommentIdForUpdate(@Param("commentId") Long commentId);

    @EntityGraph(attributePaths = "board")
    List<Comment> findTop10ByMemberOrderByCreatedAtDescCommentIdDesc(Member member);
    @EntityGraph(attributePaths = "board")
    Page<Comment> findByMemberOrderByCreatedAtDescCommentIdDesc(Member member, Pageable pageable);

    // 기간별 신규 댓글 수 집계를 명시적 JPQL로 조회
    @Query("select count(c) " +
            "from Comment c " +
            "where c.createdAt >= :startDateTime " +
            "and c.createdAt < :endDateTime")
    long countByCreatedAtBetween(@Param("startDateTime") LocalDateTime startDateTime,
                                 @Param("endDateTime") LocalDateTime endDateTime);

    @Query("select year(c.createdAt) as bucketYear, " +
            "month(c.createdAt) as bucketMonth, " +
            "day(c.createdAt) as bucketDay, " +
            "count(c) as totalCount " +
            "from Comment c " +
            "where c.createdAt >= :startDateTime " +
            "and c.createdAt < :endDateTime " +
            "group by year(c.createdAt), month(c.createdAt), day(c.createdAt)")
    List<DailyCountProjection> countDailyCreatedAtBetween(@Param("startDateTime") LocalDateTime startDateTime,
                                                          @Param("endDateTime") LocalDateTime endDateTime);
}
