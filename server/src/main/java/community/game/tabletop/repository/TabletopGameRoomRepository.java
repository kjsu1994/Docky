package community.game.tabletop.repository;

import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.entity.TabletopGameRoom;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TabletopGameRoomRepository extends JpaRepository<TabletopGameRoom, Long> {
    Optional<TabletopGameRoom> findByGameCodeAndRoomCode(TabletopGameCode gameCode, String roomCode);

    List<TabletopGameRoom> findByGameCodeAndRoomStatusOrderByCreatedAtDesc(
            TabletopGameCode gameCode,
            TabletopGameRoom.RoomStatus roomStatus
    );
}
