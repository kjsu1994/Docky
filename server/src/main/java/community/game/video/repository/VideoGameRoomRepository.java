package community.game.video.repository;

import community.game.video.entity.VideoGameCode;
import community.game.video.entity.VideoGameRoom;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface VideoGameRoomRepository extends JpaRepository<VideoGameRoom, Long> {
    Optional<VideoGameRoom> findByGameCodeAndRoomCode(VideoGameCode gameCode, String roomCode);

    List<VideoGameRoom> findByGameCodeAndRoomStatusOrderByCreatedAtDescVideoGameRoomIdDesc(
            VideoGameCode gameCode,
            VideoGameRoom.RoomStatus roomStatus,
            Pageable pageable
    );

    @Query("select room from VideoGameRoom room " +
            "where room.roomStatus in :statuses " +
            "and ((room.lastActivityAt is not null and room.lastActivityAt < :cutoff) " +
            "or (room.lastActivityAt is null and room.modifiedAt < :cutoff))")
    List<VideoGameRoom> findInactiveRooms(
            @Param("cutoff") LocalDateTime cutoff,
            @Param("statuses") List<VideoGameRoom.RoomStatus> statuses,
            Pageable pageable
    );
}
