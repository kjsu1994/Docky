package community.game.lasvegas.repository;

import community.game.lasvegas.entity.LasVegasRoom;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface LasVegasRoomRepository extends JpaRepository<LasVegasRoom, Long> {
    Optional<LasVegasRoom> findByRoomCode(String roomCode);

    List<LasVegasRoom> findByRoomStatusOrderByCreatedAtDescLasVegasRoomIdDesc(LasVegasRoom.RoomStatus roomStatus, Pageable pageable);

    @Query("select room from LasVegasRoom room " +
            "where room.roomStatus in :statuses " +
            "and ((room.lastActivityAt is not null and room.lastActivityAt < :cutoff) " +
            "or (room.lastActivityAt is null and room.modifiedAt < :cutoff))")
    List<LasVegasRoom> findInactiveRooms(
            @Param("cutoff") LocalDateTime cutoff,
            @Param("statuses") List<LasVegasRoom.RoomStatus> statuses,
            Pageable pageable
    );
}
