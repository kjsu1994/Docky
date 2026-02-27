package community.board.repository;

import com.querydsl.core.types.dsl.DateTimeExpression;
import com.querydsl.core.types.dsl.StringExpression;
import community.board.entity.Board;
import community.board.entity.QBoard;
import community.member.entity.Member;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.querydsl.QuerydslPredicateExecutor;
import org.springframework.data.querydsl.binding.QuerydslBinderCustomizer;
import org.springframework.data.querydsl.binding.QuerydslBindings;
import org.springframework.data.repository.query.Param;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import java.time.LocalDateTime;
import java.util.List;

@RepositoryRestResource
public interface BoardRepository extends JpaRepository<Board, Long>,
        QuerydslPredicateExecutor<Board>,
        QuerydslBinderCustomizer<QBoard> {

    @Modifying
    @Query("update Board p set p.viewCount = p.viewCount + 1 where p.id = :id")
    int updateViewCount(Long id);

    Page<Board> findAllByKindOfBoardAndHiddenYnFalse(Board.KindOfBoard kindOfBoard, Pageable pageable);
    List<Board> findAllByKindOfBoardAndHiddenYnFalse(Board.KindOfBoard kindOfBoard);
    Page<Board> findAllByOrderByCreatedAtDesc(Pageable pageable);
    Page<Board> findByHiddenYnOrderByCreatedAtDesc(boolean hiddenYn, Pageable pageable);

    Page<Board> findAllByMemberAndHiddenYnFalse(Member member, Pageable pageable);
    List<Board> findTop10ByMemberOrderByCreatedAtDesc(Member member);
    List<Board> findAllByMember(Member member);

    Page<Board> findByKindOfBoardAndTitleContainingAndHiddenYnFalse(Board.KindOfBoard kindOfBoard, String title, Pageable pageable);
    Page<Board> findByKindOfBoardAndContentsContainingAndHiddenYnFalse(Board.KindOfBoard kindOfBoard, String contents, Pageable pageable);
    Page<Board> findByKindOfBoardAndBoardCreatorContainingAndHiddenYnFalse(Board.KindOfBoard kindOfBoard, String boardCreator, Pageable pageable);

    @Query("select count(b) " +
            "from Board b " +
            "where b.createdAt >= :startDateTime " +
            "and b.createdAt < :endDateTime")
    long countByCreatedAtBetween(@Param("startDateTime") LocalDateTime startDateTime,
                                 @Param("endDateTime") LocalDateTime endDateTime);

    @Override
    default void customize(QuerydslBindings bindings, QBoard root) {
        bindings.excludeUnlistedProperties(true);
        bindings.including(root.title, root.contents, root.createdAt);
        bindings.bind(root.title).first(StringExpression::containsIgnoreCase);
        bindings.bind(root.contents).first(StringExpression::containsIgnoreCase);
        bindings.bind(root.createdAt).first(DateTimeExpression::eq);
    }
}
