package community.game;

import community.common.lock.DistributedSchedulerLock;
import community.game.lasvegas.service.LasVegasGameService;
import community.game.nothanks.service.NoThanksGameService;
import community.game.tabletop.service.TabletopGameRoomService;
import community.game.video.service.VideoGameRoomService;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GameRoomCleanupSchedulerTest {

    @Test
    void cleanupInactiveRoomsCallsEveryGameRoomCleanupService() {
        TabletopGameRoomService tabletopGameRoomService = mock(TabletopGameRoomService.class);
        LasVegasGameService lasVegasGameService = mock(LasVegasGameService.class);
        NoThanksGameService noThanksGameService = mock(NoThanksGameService.class);
        VideoGameRoomService videoGameRoomService = mock(VideoGameRoomService.class);
        DistributedSchedulerLock distributedSchedulerLock = mock(DistributedSchedulerLock.class);
        when(distributedSchedulerLock.runOncePerLease(eq("game-room-cleanup"), any(Duration.class), any(Runnable.class)))
                .thenAnswer(invocation -> {
                    invocation.<Runnable>getArgument(2).run();
                    return true;
                });
        GameRoomCleanupScheduler scheduler = new GameRoomCleanupScheduler(
                tabletopGameRoomService,
                lasVegasGameService,
                noThanksGameService,
                videoGameRoomService,
                distributedSchedulerLock
        );

        scheduler.cleanupInactiveRooms();

        verify(tabletopGameRoomService).cleanupInactiveRooms();
        verify(lasVegasGameService).cleanupInactiveRooms();
        verify(noThanksGameService).cleanupInactiveRooms();
        verify(videoGameRoomService).cleanupInactiveRooms();
    }

    @Test
    void cleanupInactiveRoomsSkipsWhenDistributedLockIsHeld() {
        TabletopGameRoomService tabletopGameRoomService = mock(TabletopGameRoomService.class);
        LasVegasGameService lasVegasGameService = mock(LasVegasGameService.class);
        NoThanksGameService noThanksGameService = mock(NoThanksGameService.class);
        VideoGameRoomService videoGameRoomService = mock(VideoGameRoomService.class);
        DistributedSchedulerLock distributedSchedulerLock = mock(DistributedSchedulerLock.class);
        when(distributedSchedulerLock.runOncePerLease(eq("game-room-cleanup"), any(Duration.class), any(Runnable.class)))
                .thenReturn(false);
        GameRoomCleanupScheduler scheduler = new GameRoomCleanupScheduler(
                tabletopGameRoomService,
                lasVegasGameService,
                noThanksGameService,
                videoGameRoomService,
                distributedSchedulerLock
        );

        scheduler.cleanupInactiveRooms();

        verifyNoInteractions(
                tabletopGameRoomService,
                lasVegasGameService,
                noThanksGameService,
                videoGameRoomService
        );
    }
}
