package community.game;

import community.game.lasvegas.service.LasVegasGameService;
import community.game.nothanks.service.NoThanksGameService;
import community.game.tabletop.service.TabletopGameRoomService;
import community.game.video.service.VideoGameRoomService;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class GameRoomCleanupSchedulerTest {

    @Test
    void cleanupInactiveRoomsCallsEveryGameRoomCleanupService() {
        TabletopGameRoomService tabletopGameRoomService = mock(TabletopGameRoomService.class);
        LasVegasGameService lasVegasGameService = mock(LasVegasGameService.class);
        NoThanksGameService noThanksGameService = mock(NoThanksGameService.class);
        VideoGameRoomService videoGameRoomService = mock(VideoGameRoomService.class);
        GameRoomCleanupScheduler scheduler = new GameRoomCleanupScheduler(
                tabletopGameRoomService,
                lasVegasGameService,
                noThanksGameService,
                videoGameRoomService
        );

        scheduler.cleanupInactiveRooms();

        verify(tabletopGameRoomService).cleanupInactiveRooms();
        verify(lasVegasGameService).cleanupInactiveRooms();
        verify(noThanksGameService).cleanupInactiveRooms();
        verify(videoGameRoomService).cleanupInactiveRooms();
    }
}
