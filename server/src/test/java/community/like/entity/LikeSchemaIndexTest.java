package community.like.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class LikeSchemaIndexTest {

    @Test
    void likeToggleReadIndexesStayAlignedWithFlywayMigration() throws Exception {
        assertIndex(BoardLike.class, "idx_board_like_member_board", "member_id, board_id");
        assertIndex(CommentLike.class, "idx_comment_like_member_comment", "member_id, comment_id");

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V36__like_toggle_read_indexes.sql"));
        assertThat(migration)
                .contains("IDX_BOARD_LIKE_MEMBER_BOARD")
                .contains("ON board_like (member_id, board_id)")
                .contains("IDX_COMMENT_LIKE_MEMBER_COMMENT")
                .contains("ON comment_like (member_id, comment_id)");
    }

    private static void assertIndex(Class<?> entityType, String name, String columnList) {
        Table table = entityType.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name)).contains(name);
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList)).contains(columnList);
    }
}
