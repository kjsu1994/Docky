package community.game;

import community.common.lock.DistributedSchedulerLock;
import community.game.lasvegas.service.LasVegasGameService;
import community.game.nothanks.service.NoThanksGameService;
import community.game.tabletop.service.TabletopGameRoomService;
import community.game.video.service.VideoGameRoomService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
@RequiredArgsConstructor
public class GameRoomCleanupScheduler {
    private static final String LOCK_NAME = "game-room-cleanup";

    private final TabletopGameRoomService tabletopGameRoomService;
    private final LasVegasGameService lasVegasGameService;
    private final NoThanksGameService noThanksGameService;
    private final VideoGameRoomService videoGameRoomService;
    private final DistributedSchedulerLock distributedSchedulerLock;

    @Value("${game.room-cleanup.distributed-lock-ttl-ms:300000}")
    private long distributedLockTtlMs;

    @Scheduled(
            initialDelayString = "${game.room-cleanup.initial-delay-ms:60000}",
            fixedDelayString = "${game.room-cleanup.fixed-delay-ms:600000}"
    )
    public void cleanupInactiveRooms() {
        distributedSchedulerLock.runOncePerLease(
                LOCK_NAME,
                Duration.ofMillis(Math.max(60000L, distributedLockTtlMs)),
                this::cleanupInactiveRoomsOnce
        );
    }

    private void cleanupInactiveRoomsOnce() {
        int tabletop = safeCleanup("tabletop", tabletopGameRoomService::cleanupInactiveRooms);
        int lasVegas = safeCleanup("lasVegas", lasVegasGameService::cleanupInactiveRooms);
        int noThanks = safeCleanup("noThanks", noThanksGameService::cleanupInactiveRooms);
        int video = safeCleanup("video", videoGameRoomService::cleanupInactiveRooms);
        int total = tabletop + lasVegas + noThanks + video;
        if (total > 0) {
            log.info("Cleaned inactive game rooms: tabletop={}, lasVegas={}, noThanks={}, video={}", tabletop, lasVegas, noThanks, video);
        }
    }

    private int safeCleanup(String domain, java.util.function.IntSupplier task) {
        try {
            return task.getAsInt();
        } catch (RuntimeException ex) {
            log.error("Failed to clean inactive {} game rooms", domain, ex);
            return 0;
        }
    }
}
