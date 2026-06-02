package community.todo.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class TodoSchemaIndexTest {

    @Test
    void todoRangeReadIndexStaysAlignedWithFlywayMigration() throws Exception {
        Table table = Todo.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name))
                .contains("idx_todo_item_member_due_state");
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList))
                .contains("member_id, due_date, status, createdAt, todo_id");

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_TODO_ITEM_MEMBER_DUE_STATE")
                .containsIgnoringCase("ON todo_item (member_id, due_date, status, created_at, todo_id)");
    }
}

