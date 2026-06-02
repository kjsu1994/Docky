package community.comment.repository;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class CommentRepositoryFetchGraphTest {

    @Test
    void commentReadMethodsFetchOnlyAssociationsUsedByResponses() throws Exception {
        assertEntityGraph(
                CommentRepository.class.getMethod("findVisibleByBoardId", Long.class, Pageable.class),
                "member"
        );
        assertEntityGraph(
                CommentRepository.class.getMethod("findAllByOrderByCreatedAtDescCommentIdDesc", Pageable.class),
                "board",
                "member"
        );
        assertEntityGraph(
                CommentRepository.class.getMethod("findByHiddenYnOrderByCreatedAtDescCommentIdDesc", boolean.class, Pageable.class),
                "board",
                "member"
        );
        assertEntityGraph(
                CommentRepository.class.getMethod(
                        "findTop10ByMemberOrderByCreatedAtDescCommentIdDesc",
                        community.member.entity.Member.class
                ),
                "board"
        );
    }

    private void assertEntityGraph(Method method, String... attributePaths) {
        EntityGraph entityGraph = method.getAnnotation(EntityGraph.class);
        assertThat(entityGraph).isNotNull();
        assertThat(Arrays.asList(entityGraph.attributePaths())).containsExactlyInAnyOrder(attributePaths);
    }
}
