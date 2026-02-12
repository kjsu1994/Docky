package community.comment.repository;

import community.comment.entity.Comment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {
    //26.02.12 게시글에 대한 댓글목록 조회되도록 개선
    Page<Comment> findByBoard_BoardId(Long boardId, Pageable pageable);
}
