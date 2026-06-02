package community.admin.notification.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class AdminNotificationSchemaIndexTest {

    @Test
    void adminNotificationReadIndexesStayAlignedWithFlywayMigration() throws Exception {
        Table table = AdminNotification.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name))
                .contains(
                        "idx_admin_notif_created_id",
                        "idx_admin_notif_read_created_id",
                        "idx_admin_notif_type_read_created_id"
                );
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList))
                .contains(
                        "createdAt, notification_id",
                        "read_yn, createdAt, notification_id",
                        "notification_type, read_yn, createdAt, notification_id"
                );

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V29__admin_notification_read_indexes.sql"));
        assertThat(migration)
                .contains("IDX_ADMIN_NOTIF_CREATED_ID")
                .contains("ON ADMIN_NOTIFICATION_TB (created_at, notification_id)")
                .contains("IDX_ADMIN_NOTIF_READ_CREATED_ID")
                .contains("ON ADMIN_NOTIFICATION_TB (read_yn, created_at, notification_id)")
                .contains("IDX_ADMIN_NOTIF_TYPE_READ_CREATED_ID")
                .contains("ON ADMIN_NOTIFICATION_TB (notification_type, read_yn, created_at, notification_id)");
    }
}
