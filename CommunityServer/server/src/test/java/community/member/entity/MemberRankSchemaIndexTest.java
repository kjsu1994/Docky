package community.member.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class MemberRankSchemaIndexTest {

    @Test
    void levelRankIndexStaysAlignedWithFlywayMigration() throws Exception {
        Table levelTable = Level.class.getAnnotation(Table.class);

        assertThat(levelTable).isNotNull();
        assertThat(Arrays.stream(levelTable.indexes()).map(Index::name))
                .contains("idx_level_total_rank");
        assertThat(Arrays.stream(levelTable.indexes()).map(Index::columnList))
                .contains("totalExp, LEVEL_VALUE, level_id");

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .contains("idx_level_total_rank")
                .contains("on level_tb (total_exp, level_value, level_id)");
        assertThat(migration)
                .doesNotContain("IDX_MEMBER_TREE_RANK")
                .doesNotContain("idx_member_tree_rank");
    }
}
