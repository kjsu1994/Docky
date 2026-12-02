package community.member.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class LevelExperienceLedgerSchemaIndexTest {

    @Test
    void levelExperienceLedgerReadIndexesStayAlignedWithFlywayMigration() throws Exception {
        Table table = LevelExperienceLedger.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name))
                .contains(
                        "idx_level_xp_member_created_id",
                        "idx_level_xp_member_event_created_id",
                        "idx_level_xp_member_event_key"
                );
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList))
                .contains(
                        "member_id, createdAt, ledger_id",
                        "member_id, event_type, createdAt, ledger_id",
                        "member_id, event_key"
                );

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_LEVEL_XP_MEMBER_CREATED_ID")
                .containsIgnoringCase("ON LEVEL_XP_LEDGER_TB (MEMBER_ID, CREATED_AT, LEDGER_ID)")
                .containsIgnoringCase("IDX_LEVEL_XP_MEMBER_EVENT_CREATED_ID")
                .containsIgnoringCase("ON LEVEL_XP_LEDGER_TB (MEMBER_ID, EVENT_TYPE, CREATED_AT, LEDGER_ID)")
                .containsIgnoringCase("IDX_LEVEL_XP_MEMBER_EVENT_KEY")
                .containsIgnoringCase("ON LEVEL_XP_LEDGER_TB (MEMBER_ID, EVENT_KEY)");
    }
}

