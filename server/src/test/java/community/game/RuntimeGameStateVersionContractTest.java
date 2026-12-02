package community.game;

import community.game.lasvegas.entity.LasVegasRoom;
import community.game.nothanks.entity.NoThanksRoom;
import org.junit.jupiter.api.Test;

import javax.persistence.Column;
import javax.persistence.Version;
import java.lang.reflect.Field;

import static org.assertj.core.api.Assertions.assertThat;

class RuntimeGameStateVersionContractTest {

    @Test
    void lasVegasAndNoThanksRoomsUseOptimisticStateVersionColumns() throws Exception {
        assertVersionColumn(LasVegasRoom.class);
        assertVersionColumn(NoThanksRoom.class);
    }

    private void assertVersionColumn(Class<?> entityClass) throws NoSuchFieldException {
        Field field = entityClass.getDeclaredField("stateVersion");
        assertThat(field.getAnnotation(Version.class)).isNotNull();
        Column column = field.getAnnotation(Column.class);
        assertThat(column).isNotNull();
        assertThat(column.name()).isEqualTo("STATE_VERSION");
        assertThat(column.nullable()).isFalse();
    }
}
