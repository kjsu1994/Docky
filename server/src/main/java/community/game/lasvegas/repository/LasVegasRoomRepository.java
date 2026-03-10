package community.game.lasvegas.repository;

import community.game.lasvegas.entity.LasVegasRoom;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LasVegasRoomRepository extends JpaRepository<LasVegasRoom, Long> {
    Optional<LasVegasRoom> findByRoomCode(String roomCode);

    List<LasVegasRoom> findByRoomStatusOrderByCreatedAtDesc(LasVegasRoom.RoomStatus roomStatus);
}
