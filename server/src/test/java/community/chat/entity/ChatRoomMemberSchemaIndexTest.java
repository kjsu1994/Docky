package community.chat.entity;

import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class ChatRoomMemberSchemaIndexTest {

    @Test
    void chatRoomMemberReadIndexesStayAlignedWithFlywayMigration() throws Exception {
        Table table = ChatRoomMember.class.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name))
                .contains(
                        "idx_chat_rm_member_mod",
                        "idx_chat_rm_room_member"
                );
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList))
                .contains(
                        "member_id, modifiedAt, chat_room_id, chat_room_member_id",
                        "chat_room_id, member_id"
                );

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_CHAT_RM_MEMBER_MOD")
                .containsIgnoringCase("ON chat_room_members (member_id, modified_at, chat_room_id, chat_room_member_id)")
                .containsIgnoringCase("IDX_CHAT_RM_ROOM_MEMBER")
                .containsIgnoringCase("ON chat_room_members (chat_room_id, member_id)");
    }
}

