package community.game;

import community.game.lasvegas.service.LasVegasGameService;
import community.game.nothanks.service.NoThanksGameService;
import community.game.tabletop.service.TabletopGameRoomService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class GameRoomCleanupScheduler {

    private final TabletopGameRoomService tabletopGameRoomService;
    private final LasVegasGameService lasVegasGameService;
    private final NoThanksGameService noThanksGameService;

    @Scheduled(
            initialDelayString = "${game.room-cleanup.initial-delay-ms:60000}",
            fixedDelayString = "${game.room-cleanup.fixed-delay-ms:3600000}"
    )
    public void cleanupInactiveRooms() {
        int tabletop = tabletopGameRoomService.cleanupInactiveRooms();
        int lasVegas = lasVegasGameService.cleanupInactiveRooms();
        int noThanks = noThanksGameService.cleanupInactiveRooms();
        int total = tabletop + lasVegas + noThanks;
        if (total > 0) {
            log.info("Cleaned inactive game rooms: tabletop={}, lasVegas={}, noThanks={}", tabletop, lasVegas, noThanks);
        }
    }
}
