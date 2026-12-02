package community.admin.sanction.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class AdminSanctionSchemaIndexTest {

    @Test
    void adminSanctionReadIndexesStayAlignedWithFlywayMigration() throws Exception {
        Table table = AdminSanction.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name))
                .contains(
                        "idx_admin_sanction_created_id",
                        "idx_admin_sanction_released_id",
                        "idx_admin_sanction_status_created_id",
                        "idx_admin_sanction_target_created_id",
                        "idx_admin_sanction_active_member"
                );
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList))
                .contains(
                        "createdAt, sanction_id",
                        "released_at, sanction_id",
                        "sanction_status, createdAt, sanction_id",
                        "target_member_id, createdAt, sanction_id",
                        "target_member_id, sanction_status, starts_at, ends_at"
                );

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_ADMIN_SANCTION_CREATED_ID")
                .containsIgnoringCase("ON ADMIN_SANCTION_TB (created_at, sanction_id)")
                .containsIgnoringCase("IDX_ADMIN_SANCTION_STATUS_CREATED_ID")
                .containsIgnoringCase("ON ADMIN_SANCTION_TB (sanction_status, created_at, sanction_id)")
                .containsIgnoringCase("IDX_ADMIN_SANCTION_TARGET_CREATED_ID")
                .containsIgnoringCase("ON ADMIN_SANCTION_TB (target_member_id, created_at, sanction_id)")
                .containsIgnoringCase("IDX_ADMIN_SANCTION_ACTIVE_MEMBER")
                .containsIgnoringCase("ON ADMIN_SANCTION_TB (target_member_id, sanction_status, starts_at, ends_at)");
        String releaseAuditMigration = Files.readString(Path.of("src/main/resources/db/migration/V12__admin_sanction_audit_release_index.sql"));
        assertThat(releaseAuditMigration)
                .containsIgnoringCase("IDX_ADMIN_SANCTION_RELEASED_ID")
                .containsIgnoringCase("ON ADMIN_SANCTION_TB (released_at, sanction_id)")
                .containsIgnoringCase("IDX_ADMIN_SANCTION_AUDIT_AT_ID")
                .containsIgnoringCase("ON ADMIN_SANCTION_TB (coalesce(released_at, created_at), sanction_id)");
    }
}

