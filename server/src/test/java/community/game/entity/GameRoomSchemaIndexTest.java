package community.game.entity;

import community.game.lasvegas.entity.LasVegasRoom;
import community.game.lasvegas.entity.LasVegasRoomMember;
import community.game.nothanks.entity.NoThanksRoom;
import community.game.nothanks.entity.NoThanksRoomMember;
import community.game.tabletop.entity.TabletopGameRoom;
import community.game.tabletop.entity.TabletopGameRoomMember;
import org.junit.jupiter.api.Test;

import javax.persistence.Index;
import javax.persistence.Table;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class GameRoomSchemaIndexTest {

    @Test
    void gameRoomReadIndexesStayAlignedWithFlywayMigration() throws Exception {
        assertIndex(LasVegasRoom.class, "idx_lv_room_status_created_id", "ROOM_STATUS, createdAt, LAS_VEGAS_ROOM_ID");
        assertIndex(LasVegasRoom.class, "idx_lv_room_last_activity", "ROOM_STATUS, LAST_ACTIVITY_AT");
        assertIndex(LasVegasRoomMember.class, "idx_lv_room_member_room_seat", "LAS_VEGAS_ROOM_ID, SEAT_NO");
        assertIndex(LasVegasRoomMember.class, "idx_lv_room_member_member_modified", "MEMBER_ID, modifiedAt, LAS_VEGAS_ROOM_MEMBER_ID");
        assertIndex(NoThanksRoom.class, "idx_nt_room_status_created_id", "ROOM_STATUS, createdAt, NO_THANKS_ROOM_ID");
        assertIndex(NoThanksRoom.class, "idx_nt_room_last_activity", "ROOM_STATUS, LAST_ACTIVITY_AT");
        assertIndex(NoThanksRoomMember.class, "idx_nt_room_member_room_seat", "NO_THANKS_ROOM_ID, SEAT_NO");
        assertIndex(NoThanksRoomMember.class, "idx_nt_room_member_member_modified", "MEMBER_ID, modifiedAt, NO_THANKS_ROOM_MEMBER_ID");
        assertIndex(TabletopGameRoom.class, "idx_tg_room_game_status_created_id", "GAME_CODE, ROOM_STATUS, createdAt, TABLETOP_GAME_ROOM_ID");
        assertIndex(TabletopGameRoom.class, "idx_tg_room_last_activity", "ROOM_STATUS, LAST_ACTIVITY_AT");
        assertIndex(TabletopGameRoomMember.class, "idx_tg_room_member_room_seat", "TABLETOP_GAME_ROOM_ID, SEAT_NO");
        assertIndex(TabletopGameRoomMember.class, "idx_tg_room_member_member_modified", "MEMBER_ID, modifiedAt, TABLETOP_GAME_ROOM_MEMBER_ID");

        String migration = Files.readString(Path.of("src/main/resources/db/migration/V1__init_schema.sql"));
        assertThat(migration)
                .containsIgnoringCase("IDX_LV_ROOM_STATUS_CREATED_ID")
                .containsIgnoringCase("ON LAS_VEGAS_ROOM_TB (ROOM_STATUS, CREATED_AT, LAS_VEGAS_ROOM_ID)")
                .containsIgnoringCase("IDX_LV_ROOM_MEMBER_ROOM_SEAT")
                .containsIgnoringCase("ON LAS_VEGAS_ROOM_MEMBER_TB (LAS_VEGAS_ROOM_ID, SEAT_NO)")
                .containsIgnoringCase("IDX_LV_ROOM_MEMBER_MEMBER_MOD")
                .containsIgnoringCase("ON LAS_VEGAS_ROOM_MEMBER_TB (MEMBER_ID, MODIFIED_AT, LAS_VEGAS_ROOM_MEMBER_ID)")
                .containsIgnoringCase("IDX_NT_ROOM_STATUS_CREATED_ID")
                .containsIgnoringCase("ON NO_THANKS_ROOM_TB (ROOM_STATUS, CREATED_AT, NO_THANKS_ROOM_ID)")
                .containsIgnoringCase("IDX_NT_ROOM_MEMBER_ROOM_SEAT")
                .containsIgnoringCase("ON NO_THANKS_ROOM_MEMBER_TB (NO_THANKS_ROOM_ID, SEAT_NO)")
                .containsIgnoringCase("IDX_NT_ROOM_MEMBER_MEMBER_MOD")
                .containsIgnoringCase("ON NO_THANKS_ROOM_MEMBER_TB (MEMBER_ID, MODIFIED_AT, NO_THANKS_ROOM_MEMBER_ID)")
                .containsIgnoringCase("IDX_TG_ROOM_GAME_STATUS_CREATED_ID")
                .containsIgnoringCase("ON TABLETOP_GAME_ROOM_TB (GAME_CODE, ROOM_STATUS, CREATED_AT, TABLETOP_GAME_ROOM_ID)")
                .containsIgnoringCase("IDX_TG_ROOM_MEMBER_ROOM_SEAT")
                .containsIgnoringCase("ON TABLETOP_GAME_ROOM_MEMBER_TB (TABLETOP_GAME_ROOM_ID, SEAT_NO)")
                .containsIgnoringCase("IDX_TG_ROOM_MEMBER_MEMBER_MOD")
                .containsIgnoringCase("ON TABLETOP_GAME_ROOM_MEMBER_TB (MEMBER_ID, MODIFIED_AT, TABLETOP_GAME_ROOM_MEMBER_ID)");

        String cleanupMigration = migration;
        assertThat(cleanupMigration)
                .containsIgnoringCase("IDX_LV_ROOM_LAST_ACTIVITY")
                .containsIgnoringCase("ON LAS_VEGAS_ROOM_TB (ROOM_STATUS, LAST_ACTIVITY_AT)")
                .containsIgnoringCase("IDX_NT_ROOM_LAST_ACTIVITY")
                .containsIgnoringCase("ON NO_THANKS_ROOM_TB (ROOM_STATUS, LAST_ACTIVITY_AT)")
                .containsIgnoringCase("IDX_TG_ROOM_LAST_ACTIVITY")
                .containsIgnoringCase("ON TABLETOP_GAME_ROOM_TB (ROOM_STATUS, LAST_ACTIVITY_AT)");
    }

    private static void assertIndex(Class<?> entityType, String name, String columnList) {
        Table table = entityType.getAnnotation(Table.class);

        assertThat(table).isNotNull();
        assertThat(Arrays.stream(table.indexes()).map(Index::name)).contains(name);
        assertThat(Arrays.stream(table.indexes()).map(Index::columnList)).contains(columnList);
    }
}

