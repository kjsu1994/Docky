package community.game.tabletop.repository;

import community.game.tabletop.entity.TabletopGameCode;
import community.game.tabletop.entity.TabletopGameRoom;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface TabletopGameRoomRepository extends JpaRepository<TabletopGameRoom, Long> {
    Optional<TabletopGameRoom> findByGameCodeAndRoomCode(TabletopGameCode gameCode, String roomCode);

    List<TabletopGameRoom> findByGameCodeAndRoomStatusOrderByCreatedAtDescTabletopGameRoomIdDesc(
            TabletopGameCode gameCode,
            TabletopGameRoom.RoomStatus roomStatus,
            Pageable pageable
    );

    @Query("select room from TabletopGameRoom room " +
            "where room.roomStatus in :statuses " +
            "and ((room.lastActivityAt is not null and room.lastActivityAt < :cutoff) " +
            "or (room.lastActivityAt is null and room.modifiedAt < :cutoff))")
    List<TabletopGameRoom> findInactiveRooms(
            @Param("cutoff") LocalDateTime cutoff,
            @Param("statuses") List<TabletopGameRoom.RoomStatus> statuses,
            Pageable pageable
    );
}
