package community.comment.repository;

import community.comment.entity.Comment;
import community.member.entity.Member;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {
    // 게시글 기준 댓글 목록 조회
    Page<Comment> findByBoard_BoardIdAndHiddenYnFalse(Long boardId, Pageable pageable);
    Page<Comment> findByHiddenYnOrderByCreatedAtDesc(boolean hiddenYn, Pageable pageable);
    Page<Comment> findAllByOrderByCreatedAtDesc(Pageable pageable);

    List<Comment> findTop10ByMemberOrderByCreatedAtDesc(Member member);
    List<Comment> findAllByMember(Member member);

    // 기간별 신규 댓글 수 집계를 명시적 JPQL로 조회
    @Query("select count(c) " +
            "from Comment c " +
            "where c.createdAt >= :startDateTime " +
            "and c.createdAt < :endDateTime")
    long countByCreatedAtBetween(@Param("startDateTime") LocalDateTime startDateTime,
                                 @Param("endDateTime") LocalDateTime endDateTime);
}
