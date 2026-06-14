package community.game.video.repository;

import community.game.video.entity.VideoGameCode;
import community.game.video.entity.VideoGameRoom;
import community.game.video.entity.VideoGameRoomMember;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VideoGameRoomMemberRepository extends JpaRepository<VideoGameRoomMember, Long> {
    List<VideoGameRoomMember> findByRoomVideoGameRoomIdOrderBySeatNoAsc(Long roomId);

    void deleteByRoomVideoGameRoomId(Long roomId);

    Optional<VideoGameRoomMember> findByRoomVideoGameRoomIdAndMemberMemberId(Long roomId, Long memberId);

    boolean existsByRoomVideoGameRoomIdAndMemberMemberId(Long roomId, Long memberId);

    boolean existsByRoomVideoGameRoomIdAndRoomGameCodeAndMemberMemberId(Long roomId, VideoGameCode gameCode, Long memberId);

    List<VideoGameRoomMember> findByMemberMemberIdAndRoomGameCodeAndRoomRoomStatusInOrderByModifiedAtDescVideoGameRoomMemberIdDesc(
            Long memberId,
            VideoGameCode gameCode,
            List<VideoGameRoom.RoomStatus> roomStatuses,
            Pageable pageable
    );
}
