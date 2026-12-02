package community.board.repository;

import com.querydsl.core.types.dsl.DateTimeExpression;
import com.querydsl.core.types.dsl.StringExpression;
import community.board.entity.Board;
import community.board.entity.QBoard;
import community.common.projection.DailyCountProjection;
import community.member.entity.Member;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.querydsl.QuerydslPredicateExecutor;
import org.springframework.data.querydsl.binding.QuerydslBinderCustomizer;
import org.springframework.data.querydsl.binding.QuerydslBindings;
import org.springframework.data.repository.query.Param;

import javax.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface BoardRepository extends JpaRepository<Board, Long>,
        QuerydslPredicateExecutor<Board>,
        QuerydslBinderCustomizer<QBoard> {

    @Modifying
    @Query("update Board p set p.viewCount = p.viewCount + 1 where p.id = :id")
    int updateViewCount(Long id);

    Page<Board> findAllByKindOfBoardAndHiddenYnFalse(Board.KindOfBoard kindOfBoard, Pageable pageable);
    @EntityGraph(attributePaths = "member")
    @Query("select b from Board b where b.kindOfBoard = :kindOfBoard and b.hiddenYn = false")
    Page<Board> findVisibleListByKindWithMember(@Param("kindOfBoard") Board.KindOfBoard kindOfBoard, Pageable pageable);

    // 랭킹 계산 및 응답에 필요한 최소 컬럼만 조회해 100KB CLOB 본문 과다 로딩을 제거한다.
    @Query(
            value = "select b.boardId as boardId, b.title as title, b.likeCount as likeCount, " +
                    "b.viewCount as viewCount, b.createdAt as createdAt " +
                    "from Board b where b.kindOfBoard = :kindOfBoard and b.hiddenYn = false",
            countQuery = "select count(b) from Board b where b.kindOfBoard = :kindOfBoard and b.hiddenYn = false"
    )
    Page<BoardRankProjection> findRankCandidatesByKind(@Param("kindOfBoard") Board.KindOfBoard kindOfBoard, Pageable pageable);

    interface BoardRankProjection {
        Long getBoardId();
        String getTitle();
        int getLikeCount();
        int getViewCount();
        LocalDateTime getCreatedAt();
    }
    @EntityGraph(attributePaths = "member")
    Page<Board> findByKindOfBoardInAndHiddenYnFalse(List<Board.KindOfBoard> kindOfBoards, Pageable pageable);
    @EntityGraph(attributePaths = "member")
    Page<Board> findAllByOrderByCreatedAtDescBoardIdDesc(Pageable pageable);
    @EntityGraph(attributePaths = "member")
    Page<Board> findByHiddenYnOrderByCreatedAtDescBoardIdDesc(boolean hiddenYn, Pageable pageable);

    @EntityGraph(attributePaths = "member")
    Page<Board> findAllByMemberAndHiddenYnFalse(Member member, Pageable pageable);
    Page<Board> findByMemberOrderByCreatedAtDescBoardIdDesc(Member member, Pageable pageable);
    List<Board> findTop10ByMemberOrderByCreatedAtDescBoardIdDesc(Member member);

    @EntityGraph(attributePaths = "member")
    Page<Board> findByKindOfBoardAndTitleContainingAndHiddenYnFalse(Board.KindOfBoard kindOfBoard, String title, Pageable pageable);
    @EntityGraph(attributePaths = "member")
    Page<Board> findByKindOfBoardAndContentsContainingAndHiddenYnFalse(Board.KindOfBoard kindOfBoard, String contents, Pageable pageable);
    @EntityGraph(attributePaths = "member")
    Page<Board> findByKindOfBoardAndBoardCreatorContainingAndHiddenYnFalse(Board.KindOfBoard kindOfBoard, String boardCreator, Pageable pageable);

    @EntityGraph(attributePaths = "member")
    Optional<Board> findByBoardId(Long boardId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Board b where b.boardId = :boardId and b.hiddenYn = false")
    Optional<Board> findVisibleByBoardIdForUpdate(@Param("boardId") Long boardId);

    @Query("select b from Board b " +
            "where b.kindOfBoard = :kindOfBoard " +
            "and b.hiddenYn = false " +
            "and (b.title like concat('%', concat(:keyword, '%')) " +
            "or b.contents like concat('%', concat(:keyword, '%')) " +
            "or b.boardCreator like concat('%', concat(:keyword, '%')))")
    @EntityGraph(attributePaths = "member")
    Page<Board> searchVisibleByKindAndKeyword(@Param("kindOfBoard") Board.KindOfBoard kindOfBoard,
                                              @Param("keyword") String keyword,
                                              Pageable pageable);

    @Query("select count(b) " +
            "from Board b " +
            "where b.createdAt >= :startDateTime " +
            "and b.createdAt < :endDateTime")
    long countByCreatedAtBetween(@Param("startDateTime") LocalDateTime startDateTime,
                                 @Param("endDateTime") LocalDateTime endDateTime);

    @Query("select year(b.createdAt) as bucketYear, " +
            "month(b.createdAt) as bucketMonth, " +
            "day(b.createdAt) as bucketDay, " +
            "count(b) as totalCount " +
            "from Board b " +
            "where b.createdAt >= :startDateTime " +
            "and b.createdAt < :endDateTime " +
            "group by year(b.createdAt), month(b.createdAt), day(b.createdAt)")
    List<DailyCountProjection> countDailyCreatedAtBetween(@Param("startDateTime") LocalDateTime startDateTime,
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
