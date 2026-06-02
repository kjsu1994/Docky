package community.admin.audit.entity;

import community.admin.moderation.entity.AdminModerationAction;
import community.admin.role.entity.AdminRoleAudit;
import community.stats.entity.AnomalyActionLog;
import community.stats.entity.AnomalyIncident;
import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class AdminAuditSchemaIndexTest {

    @Test
    void adminAuditAndAnomalyIndexesStayAlignedWithFlywayMigration() throws Exception {
        assertIndex(AdminRoleAudit.class, "idx_admin_role_audit_created_id", "createdAt, role_audit_id");
        assertIndex(AdminModerationAction.class, "idx_admin_mod_action_created_id", "createdAt, moderation_action_id");
        assertIndex(AnomalyIncident.class, "idx_anomaly_incident_created_id", "createdAt, incident_id");
        assertIndex(AnomalyIncident.class, "idx_anomaly_incident_status_created_id", "incident_status, createdAt, incident_id");
        assertIndex(AnomalyIncident.class, "idx_anomaly_incident_resolved_id", "resolved_at, incident_id");
        assertIndex(AnomalyIncident.class, "idx_anomaly_incident_created_actor", "createdAt, actor_id");
        assertIndex(AnomalyActionLog.class, "idx_anomaly_action_log_created_id", "created_at, action_log_id");
        assertIndex(AnomalyActionLog.class, "idx_anomaly_action_log_incident_created_id", "incident_id, created_at, action_log_id");

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_ADMIN_ROLE_AUDIT_CREATED_ID")
                .containsIgnoringCase("ON ADMIN_ROLE_AUDIT_TB (created_at, role_audit_id)")
                .containsIgnoringCase("IDX_ADMIN_MOD_ACTION_CREATED_ID")
                .containsIgnoringCase("ON ADMIN_MODERATION_ACTION_TB (created_at, moderation_action_id)")
                .containsIgnoringCase("IDX_ANOMALY_INCIDENT_CREATED_ID")
                .containsIgnoringCase("ON ANOMALY_INCIDENT_TB (created_at, incident_id)")
                .containsIgnoringCase("IDX_ANOMALY_INCIDENT_STATUS_CREATED_ID")
                .containsIgnoringCase("ON ANOMALY_INCIDENT_TB (incident_status, created_at, incident_id)")
                .containsIgnoringCase("IDX_ANOMALY_INCIDENT_RESOLVED_ID")
                .containsIgnoringCase("ON ANOMALY_INCIDENT_TB (resolved_at, incident_id)")
                .containsIgnoringCase("IDX_ANOMALY_INCIDENT_CREATED_ACTOR")
                .containsIgnoringCase("ON ANOMALY_INCIDENT_TB (created_at, actor_id)")
                .containsIgnoringCase("IDX_ANOMALY_ACTION_LOG_CREATED_ID")
                .containsIgnoringCase("ON ANOMALY_ACTION_LOG_TB (created_at, action_log_id)")
                .containsIgnoringCase("IDX_ANOMALY_ACTION_LOG_INCIDENT_CREATED_ID")
                .containsIgnoringCase("ON ANOMALY_ACTION_LOG_TB (incident_id, created_at, action_log_id)");
    }

    private static void assertIndex(Class<?> entityType, String name, String columnList) {
        Table table = entityType.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name)).contains(name);
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList)).contains(columnList);
    }
}

