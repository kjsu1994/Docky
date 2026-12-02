package community.board.repository;

import community.board.entity.Board;
import community.member.entity.Member;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class BoardRepositoryFetchGraphTest {

    @Test
    void boardReadMethodsFetchOnlyAuthorAssociationUsedByResponses() throws Exception {
        assertEntityGraph(
                BoardRepository.class.getMethod(
                        "findVisibleListByKindWithMember",
                        Board.KindOfBoard.class,
                        Pageable.class
                ),
                "member"
        );
        assertEntityGraph(
                BoardRepository.class.getMethod("findByKindOfBoardInAndHiddenYnFalse", List.class, Pageable.class),
                "member"
        );
        assertEntityGraph(
                BoardRepository.class.getMethod("findAllByOrderByCreatedAtDescBoardIdDesc", Pageable.class),
                "member"
        );
        assertEntityGraph(
                BoardRepository.class.getMethod("findByHiddenYnOrderByCreatedAtDescBoardIdDesc", boolean.class, Pageable.class),
                "member"
        );
        assertEntityGraph(
                BoardRepository.class.getMethod("findAllByMemberAndHiddenYnFalse", Member.class, Pageable.class),
                "member"
        );
        assertEntityGraph(
                BoardRepository.class.getMethod(
                        "findByKindOfBoardAndTitleContainingAndHiddenYnFalse",
                        Board.KindOfBoard.class,
                        String.class,
                        Pageable.class
                ),
                "member"
        );
        assertEntityGraph(
                BoardRepository.class.getMethod(
                        "findByKindOfBoardAndContentsContainingAndHiddenYnFalse",
                        Board.KindOfBoard.class,
                        String.class,
                        Pageable.class
                ),
                "member"
        );
        assertEntityGraph(
                BoardRepository.class.getMethod(
                        "findByKindOfBoardAndBoardCreatorContainingAndHiddenYnFalse",
                        Board.KindOfBoard.class,
                        String.class,
                        Pageable.class
                ),
                "member"
        );
        assertEntityGraph(
                BoardRepository.class.getMethod(
                        "searchVisibleByKindAndKeyword",
                        Board.KindOfBoard.class,
                        String.class,
                        Pageable.class
                ),
                "member"
        );
        assertEntityGraph(
                BoardRepository.class.getMethod("findByBoardId", Long.class),
                "member"
        );
    }

    @Test
    void rankingCandidateQueryDoesNotFetchMembers() throws Exception {
        Method method = BoardRepository.class.getMethod(
                "findAllByKindOfBoardAndHiddenYnFalse",
                Board.KindOfBoard.class,
                Pageable.class
        );

        assertThat(method.getAnnotation(EntityGraph.class)).isNull();
    }

    private void assertEntityGraph(Method method, String... attributePaths) {
        EntityGraph entityGraph = method.getAnnotation(EntityGraph.class);
        assertThat(entityGraph).isNotNull();
        assertThat(Arrays.asList(entityGraph.attributePaths())).containsExactlyInAnyOrder(attributePaths);
    }
}
