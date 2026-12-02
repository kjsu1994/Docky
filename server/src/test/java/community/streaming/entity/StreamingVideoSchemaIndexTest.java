package community.streaming.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class StreamingVideoSchemaIndexTest {

    @Test
    void streamingVideoReadIndexesStayAlignedWithFlywayMigration() throws Exception {
        Table table = StreamingVideo.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name))
                .contains(
                        "idx_streaming_video_created_id",
                        "idx_streaming_video_status_created_id"
                );
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList))
                .contains(
                        "createdAt, video_id",
                        "status, createdAt, video_id"
                );

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_STREAMING_VIDEO_CREATED_ID")
                .containsIgnoringCase("ON streaming_video (created_at, video_id)")
                .containsIgnoringCase("IDX_STREAMING_VIDEO_STATUS_CREATED_ID")
                .containsIgnoringCase("ON streaming_video (status, created_at, video_id)");
    }
}

