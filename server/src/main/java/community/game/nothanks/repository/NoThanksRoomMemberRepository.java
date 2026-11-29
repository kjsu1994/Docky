package community.game.nothanks.repository;

import community.game.nothanks.entity.NoThanksRoom;
import community.game.nothanks.entity.NoThanksRoomMember;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface NoThanksRoomMemberRepository extends JpaRepository<NoThanksRoomMember, Long> {
    @EntityGraph(attributePaths = {"member", "member.level"})
    List<NoThanksRoomMember> findByRoomNoThanksRoomIdOrderBySeatNoAsc(Long roomId);

    // 대기방·내 참여방 목록의 방별 멤버 조회 N+1을 단일 배치 쿼리로 통합한다.
    @Query("select rm from NoThanksRoomMember rm " +
            "join fetch rm.member m " +
            "left join fetch m.level " +
            "where rm.room.noThanksRoomId in :roomIds " +
            "order by rm.room.noThanksRoomId asc, rm.seatNo asc")
    List<NoThanksRoomMember> findWithMemberAndLevelByRoomIds(@Param("roomIds") Collection<Long> roomIds);

    void deleteByRoomNoThanksRoomId(Long roomId);

    Optional<NoThanksRoomMember> findByRoomNoThanksRoomIdAndMemberMemberId(Long roomId, Long memberId);

    boolean existsByRoomNoThanksRoomIdAndMemberMemberId(Long roomId, Long memberId);

    @EntityGraph(attributePaths = {"room"})
    List<NoThanksRoomMember> findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescNoThanksRoomMemberIdDesc(
            Long memberId,
            List<NoThanksRoom.RoomStatus> roomStatuses,
            Pageable pageable
    );
}
