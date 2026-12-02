package community.comment.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class CommentSchemaIndexTest {

    @Test
    void commentReadIndexesStayAlignedWithFlywayMigration() throws Exception {
        Table table = Comment.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name))
                .contains(
                        "idx_comment_board_hid_id",
                        "idx_comment_hid_created",
                        "idx_comment_created_id",
                        "idx_comment_member_created"
                );

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_COMMENT_BOARD_HID_ID")
                .containsIgnoringCase("ON BOARD_COMMENT (board_id, hidden_yn, comment_id)")
                .containsIgnoringCase("IDX_COMMENT_HID_CREATED")
                .containsIgnoringCase("ON BOARD_COMMENT (hidden_yn, created_at, comment_id)")
                .containsIgnoringCase("IDX_COMMENT_CREATED_ID")
                .containsIgnoringCase("ON BOARD_COMMENT (created_at, comment_id)")
                .containsIgnoringCase("IDX_COMMENT_MEMBER_CREATED")
                .containsIgnoringCase("ON BOARD_COMMENT (member_id, created_at, comment_id)");
    }
}

