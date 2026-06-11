package community.game.tabletop.repository;

import community.game.tabletop.entity.TabletopGameRoom;
import community.game.tabletop.entity.TabletopGameRoomMember;
import community.game.tabletop.entity.TabletopGameCode;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TabletopGameRoomMemberRepository extends JpaRepository<TabletopGameRoomMember, Long> {
    List<TabletopGameRoomMember> findByRoomTabletopGameRoomIdOrderBySeatNoAsc(Long roomId);

    void deleteByRoomTabletopGameRoomId(Long roomId);

    Optional<TabletopGameRoomMember> findByRoomTabletopGameRoomIdAndMemberMemberId(Long roomId, Long memberId);

    boolean existsByRoomTabletopGameRoomIdAndMemberMemberId(Long roomId, Long memberId);

    boolean existsByRoomTabletopGameRoomIdAndRoomGameCodeAndMemberMemberId(
            Long roomId,
            TabletopGameCode gameCode,
            Long memberId
    );

    List<TabletopGameRoomMember> findByMemberMemberIdAndRoomGameCodeAndRoomRoomStatusInOrderByModifiedAtDescTabletopGameRoomMemberIdDesc(
            Long memberId,
            TabletopGameCode gameCode,
            List<TabletopGameRoom.RoomStatus> roomStatuses,
            Pageable pageable
    );
}
