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
    void memberAndLevelRankIndexesStayAlignedWithFlywayMigration() throws Exception {
        Table memberTable = Member.class.getAnnotation(Table.class);
        Table levelTable = Level.class.getAnnotation(Table.class);

        assertThat(memberTable).isNotNull();
        assertThat(Arrays.stream(memberTable.indexes()).map(Index::name))
                .contains("idx_member_tree_rank");
        assertThat(Arrays.stream(memberTable.indexes()).map(Index::columnList))
                .contains("treeCount, member_id");

        assertThat(levelTable).isNotNull();
        assertThat(Arrays.stream(levelTable.indexes()).map(Index::name))
                .contains("idx_level_total_rank");
        assertThat(Arrays.stream(levelTable.indexes()).map(Index::columnList))
                .contains("totalExp, LEVEL_VALUE, level_id");

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V41__member_rank_read_indexes.sql"));
        assertThat(migration)
                .contains("IDX_MEMBER_TREE_RANK")
                .contains("ON MEMBER (TREE_COUNT, MEMBER_ID)")
                .contains("IDX_LEVEL_TOTAL_RANK")
                .contains("ON LEVEL_TB (TOTAL_EXP, LEVEL_VALUE, LEVEL_ID)");
    }
}
