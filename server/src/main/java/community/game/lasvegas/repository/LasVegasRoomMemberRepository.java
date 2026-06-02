package community.game.lasvegas.repository;

import community.game.lasvegas.entity.LasVegasRoomMember;
import community.game.lasvegas.entity.LasVegasRoom;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LasVegasRoomMemberRepository extends JpaRepository<LasVegasRoomMember, Long> {
    List<LasVegasRoomMember> findByRoomLasVegasRoomIdOrderBySeatNoAsc(Long roomId);

    void deleteByRoomLasVegasRoomId(Long roomId);

    Optional<LasVegasRoomMember> findByRoomLasVegasRoomIdAndMemberMemberId(Long roomId, Long memberId);

    boolean existsByRoomLasVegasRoomIdAndMemberMemberId(Long roomId, Long memberId);

    long countByRoomLasVegasRoomId(Long roomId);

    List<LasVegasRoomMember> findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescLasVegasRoomMemberIdDesc(
            Long memberId,
            List<LasVegasRoom.RoomStatus> roomStatuses,
            Pageable pageable
    );
}
