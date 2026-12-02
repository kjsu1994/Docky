package community.game.video.repository;

import community.game.video.entity.VideoGameCode;
import community.game.video.entity.VideoGameRoom;
import community.game.video.entity.VideoGameRoomMember;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface VideoGameRoomMemberRepository extends JpaRepository<VideoGameRoomMember, Long> {
    @EntityGraph(attributePaths = {"member", "member.level"})
    List<VideoGameRoomMember> findByRoomVideoGameRoomIdOrderBySeatNoAsc(Long roomId);

    // 대기방·내 참여방 목록의 방별 멤버 조회 N+1을 단일 배치 쿼리로 통합한다.
    @Query("select rm from VideoGameRoomMember rm " +
            "join fetch rm.member m " +
            "left join fetch m.level " +
            "where rm.room.videoGameRoomId in :roomIds " +
            "order by rm.room.videoGameRoomId asc, rm.seatNo asc")
    List<VideoGameRoomMember> findWithMemberAndLevelByRoomIds(@Param("roomIds") Collection<Long> roomIds);

    void deleteByRoomVideoGameRoomId(Long roomId);

    Optional<VideoGameRoomMember> findByRoomVideoGameRoomIdAndMemberMemberId(Long roomId, Long memberId);

    boolean existsByRoomVideoGameRoomIdAndMemberMemberId(Long roomId, Long memberId);

    boolean existsByRoomVideoGameRoomIdAndRoomGameCodeAndMemberMemberId(Long roomId, VideoGameCode gameCode, Long memberId);

    @EntityGraph(attributePaths = {"room"})
    List<VideoGameRoomMember> findByMemberMemberIdAndRoomGameCodeAndRoomRoomStatusInOrderByModifiedAtDescVideoGameRoomMemberIdDesc(
            Long memberId,
            VideoGameCode gameCode,
            List<VideoGameRoom.RoomStatus> roomStatuses,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"room"})
    List<VideoGameRoomMember> findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescVideoGameRoomMemberIdDesc(
            Long memberId,
            List<VideoGameRoom.RoomStatus> roomStatuses,
            Pageable pageable
    );
}
