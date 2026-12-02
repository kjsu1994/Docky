package community.board.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class BoardSchemaIndexTest {

    @Test
    void boardReadIndexesStayAlignedWithFlywayMigration() throws Exception {
        Table table = Board.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name))
                .contains(
                        "idx_board_kind_hid_created",
                        "idx_board_kind_hid_rank",
                        "idx_board_member_hid_created",
                        "idx_board_created_id",
                        "idx_board_hid_created_id"
                );
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList))
                .contains(
                        "kindOfBoard, hiddenYn, createdAt, board_id",
                        "kindOfBoard, hiddenYn, likeCount, viewCount, createdAt, board_id",
                        "member_id, hiddenYn, createdAt, board_id",
                        "createdAt, board_id",
                        "hiddenYn, createdAt, board_id"
                );

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_BOARD_KIND_HID_CREATED")
                .containsIgnoringCase("ON board (kind_of_board, hidden_yn, created_at, board_id)")
                .containsIgnoringCase("IDX_BOARD_KIND_HID_RANK")
                .containsIgnoringCase("ON board (kind_of_board, hidden_yn, like_count, view_count, created_at, board_id)")
                .containsIgnoringCase("IDX_BOARD_MEMBER_HID_CREATED")
                .containsIgnoringCase("ON board (member_id, hidden_yn, created_at, board_id)");

        String adminMigration = migration;
        assertThat(adminMigration)
                .containsIgnoringCase("IDX_BOARD_CREATED_ID")
                .containsIgnoringCase("ON board (created_at, board_id)")
                .containsIgnoringCase("IDX_BOARD_HID_CREATED_ID")
                .containsIgnoringCase("ON board (hidden_yn, created_at, board_id)");
    }

    @Test
    void uploadFileBoardReadIndexStaysAlignedWithFlywayMigration() throws Exception {
        Table table = UploadFile.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name))
                .contains("idx_upload_file_board_file");
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList))
                .contains("board_id, file_id");

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_UPLOAD_FILE_BOARD_FILE")
                .containsIgnoringCase("ON upload_file (board_id, file_id)");
    }
}

