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

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V25__board_read_indexes.sql"));
        assertThat(migration)
                .contains("IDX_BOARD_KIND_HID_CREATED")
                .contains("ON board (kind_of_board, hidden_yn, created_at, board_id)")
                .contains("IDX_BOARD_KIND_HID_RANK")
                .contains("ON board (kind_of_board, hidden_yn, like_count, view_count, created_at, board_id)")
                .contains("IDX_BOARD_MEMBER_HID_CREATED")
                .contains("ON board (member_id, hidden_yn, created_at, board_id)");

        String adminMigration = Files.readString(Path.of("src/main/resources/db/migration/V27__board_admin_read_indexes.sql"));
        assertThat(adminMigration)
                .contains("IDX_BOARD_CREATED_ID")
                .contains("ON board (created_at, board_id)")
                .contains("IDX_BOARD_HID_CREATED_ID")
                .contains("ON board (hidden_yn, created_at, board_id)");
    }

    @Test
    void uploadFileBoardReadIndexStaysAlignedWithFlywayMigration() throws Exception {
        Table table = UploadFile.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name))
                .contains("idx_upload_file_board_file");
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList))
                .contains("board_id, file_id");

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V40__upload_file_board_read_index.sql"));
        assertThat(migration)
                .contains("IDX_UPLOAD_FILE_BOARD_FILE")
                .contains("ON upload_file (board_id, file_id)");
    }
}
