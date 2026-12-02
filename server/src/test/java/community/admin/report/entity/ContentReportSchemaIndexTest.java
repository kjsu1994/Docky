package community.admin.report.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class ContentReportSchemaIndexTest {

    @Test
    void contentReportReadIndexesStayAlignedWithFlywayMigration() throws Exception {
        Table table = ContentReport.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name))
                .contains(
                        "idx_report_reporter_created_id",
                        "idx_report_status_created_id",
                        "idx_report_created_id",
                        "idx_report_handled_id",
                        "idx_report_duplicate_open",
                        "idx_report_target_created_id"
                );

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_REPORT_REPORTER_CREATED_ID")
                .containsIgnoringCase("ON CONTENT_REPORT_TB (reporter_member_id, created_at, report_id)")
                .containsIgnoringCase("IDX_REPORT_STATUS_CREATED_ID")
                .containsIgnoringCase("ON CONTENT_REPORT_TB (report_status, created_at, report_id)")
                .containsIgnoringCase("IDX_REPORT_CREATED_ID")
                .containsIgnoringCase("ON CONTENT_REPORT_TB (created_at, report_id)")
                .containsIgnoringCase("IDX_REPORT_HANDLED_ID")
                .containsIgnoringCase("ON CONTENT_REPORT_TB (handled_at, report_id)")
                .containsIgnoringCase("IDX_REPORT_DUPLICATE_OPEN")
                .containsIgnoringCase("ON CONTENT_REPORT_TB (reporter_member_id, target_type, target_id, report_status)")
                .containsIgnoringCase("IDX_REPORT_TARGET_CREATED_ID")
                .containsIgnoringCase("ON CONTENT_REPORT_TB (target_type, target_id, created_at, report_id)");
    }
}

