package community.game.nothanks.repository;

import community.game.nothanks.entity.NoThanksRoom;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NoThanksRoomRepository extends JpaRepository<NoThanksRoom, Long> {
    Optional<NoThanksRoom> findByRoomCode(String roomCode);

    List<NoThanksRoom> findByRoomStatusOrderByCreatedAtDesc(NoThanksRoom.RoomStatus roomStatus);
}
