package community.game.nothanks.repository;

import community.game.nothanks.entity.NoThanksRoom;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface NoThanksRoomRepository extends JpaRepository<NoThanksRoom, Long> {
    Optional<NoThanksRoom> findByRoomCode(String roomCode);

    List<NoThanksRoom> findByRoomStatusOrderByCreatedAtDescNoThanksRoomIdDesc(NoThanksRoom.RoomStatus roomStatus, Pageable pageable);

    @Query("select room from NoThanksRoom room " +
            "where room.roomStatus in :statuses " +
            "and ((room.lastActivityAt is not null and room.lastActivityAt < :cutoff) " +
            "or (room.lastActivityAt is null and room.modifiedAt < :cutoff))")
    List<NoThanksRoom> findInactiveRooms(
            @Param("cutoff") LocalDateTime cutoff,
            @Param("statuses") List<NoThanksRoom.RoomStatus> statuses,
            Pageable pageable
    );
}
