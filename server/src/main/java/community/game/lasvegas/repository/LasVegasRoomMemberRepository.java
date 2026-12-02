package community.game.lasvegas.repository;

import community.game.lasvegas.entity.LasVegasRoomMember;
import community.game.lasvegas.entity.LasVegasRoom;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface LasVegasRoomMemberRepository extends JpaRepository<LasVegasRoomMember, Long> {
    @EntityGraph(attributePaths = {"member", "member.level"})
    List<LasVegasRoomMember> findByRoomLasVegasRoomIdOrderBySeatNoAsc(Long roomId);

    // 대기방·내 참여방 목록의 방별 멤버 조회 N+1을 단일 배치 쿼리로 통합한다.
    @Query("select rm from LasVegasRoomMember rm " +
            "join fetch rm.member m " +
            "left join fetch m.level " +
            "where rm.room.lasVegasRoomId in :roomIds " +
            "order by rm.room.lasVegasRoomId asc, rm.seatNo asc")
    List<LasVegasRoomMember> findWithMemberAndLevelByRoomIds(@Param("roomIds") Collection<Long> roomIds);

    void deleteByRoomLasVegasRoomId(Long roomId);

    Optional<LasVegasRoomMember> findByRoomLasVegasRoomIdAndMemberMemberId(Long roomId, Long memberId);

    boolean existsByRoomLasVegasRoomIdAndMemberMemberId(Long roomId, Long memberId);

    long countByRoomLasVegasRoomId(Long roomId);

    @EntityGraph(attributePaths = {"room"})
    List<LasVegasRoomMember> findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescLasVegasRoomMemberIdDesc(
            Long memberId,
            List<LasVegasRoom.RoomStatus> roomStatuses,
            Pageable pageable
    );
}
