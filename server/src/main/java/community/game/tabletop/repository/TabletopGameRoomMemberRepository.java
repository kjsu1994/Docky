package community.game.tabletop.repository;

import community.game.tabletop.entity.TabletopGameRoom;
import community.game.tabletop.entity.TabletopGameRoomMember;
import community.game.tabletop.entity.TabletopGameCode;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TabletopGameRoomMemberRepository extends JpaRepository<TabletopGameRoomMember, Long> {
    @EntityGraph(attributePaths = {"member", "member.level"})
    List<TabletopGameRoomMember> findByRoomTabletopGameRoomIdOrderBySeatNoAsc(Long roomId);

    // 대기방·내 참여방 목록의 방별 멤버 조회 N+1을 단일 배치 쿼리로 통합한다.
    @Query("select rm from TabletopGameRoomMember rm " +
            "join fetch rm.member m " +
            "left join fetch m.level " +
            "where rm.room.tabletopGameRoomId in :roomIds " +
            "order by rm.room.tabletopGameRoomId asc, rm.seatNo asc")
    List<TabletopGameRoomMember> findWithMemberAndLevelByRoomIds(@Param("roomIds") Collection<Long> roomIds);

    void deleteByRoomTabletopGameRoomId(Long roomId);

    Optional<TabletopGameRoomMember> findByRoomTabletopGameRoomIdAndMemberMemberId(Long roomId, Long memberId);

    boolean existsByRoomTabletopGameRoomIdAndMemberMemberId(Long roomId, Long memberId);

    boolean existsByRoomTabletopGameRoomIdAndRoomGameCodeAndMemberMemberId(
            Long roomId,
            TabletopGameCode gameCode,
            Long memberId
    );

    @EntityGraph(attributePaths = {"room"})
    List<TabletopGameRoomMember> findByMemberMemberIdAndRoomGameCodeAndRoomRoomStatusInOrderByModifiedAtDescTabletopGameRoomMemberIdDesc(
            Long memberId,
            TabletopGameCode gameCode,
            List<TabletopGameRoom.RoomStatus> roomStatuses,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"room"})
    List<TabletopGameRoomMember> findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescTabletopGameRoomMemberIdDesc(
            Long memberId,
            List<TabletopGameRoom.RoomStatus> roomStatuses,
            Pageable pageable
    );
}
