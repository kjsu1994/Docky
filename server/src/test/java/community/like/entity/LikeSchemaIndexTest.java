package community.like.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Table;
import javax.persistence.UniqueConstraint;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class LikeSchemaIndexTest {

    @Test
    void likeToggleUniquenessConstraintsStayAlignedWithFlywayMigration() throws Exception {
        assertUniqueConstraint(BoardLike.class, "uk_board_like_member_board", "member_id", "board_id");
        assertUniqueConstraint(CommentLike.class, "uk_comment_like_member_comment", "member_id", "comment_id");

        String migration = Files.readString(Path.of(
                "src/main/resources/db/migration/V2__dedupe_like_toggles_and_unique_constraints.sql"
        ));
        assertThat(migration)
                .containsIgnoringCase("delete from board_like")
                .containsIgnoringCase("delete from comment_like")
                .containsIgnoringCase("drop index idx_board_like_member_board")
                .containsIgnoringCase("drop index idx_comment_like_member_comment")
                .containsIgnoringCase("add constraint uk_board_like_member_board unique (member_id, board_id)")
                .containsIgnoringCase("add constraint uk_comment_like_member_comment unique (member_id, comment_id)");
    }

    private static void assertUniqueConstraint(Class<?> entityType, String name, String... columnNames) {
        Table table = entityType.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.uniqueConstraints()).map(UniqueConstraint::name)).contains(name);
        assertThat(Arrays.stream(table.uniqueConstraints()).map(UniqueConstraint::columnNames))
                .anySatisfy(actual -> assertThat(actual).containsExactly(columnNames));
    }
}

