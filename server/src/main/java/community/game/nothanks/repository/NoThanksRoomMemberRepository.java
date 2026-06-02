package community.game.nothanks.repository;

import community.game.nothanks.entity.NoThanksRoom;
import community.game.nothanks.entity.NoThanksRoomMember;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NoThanksRoomMemberRepository extends JpaRepository<NoThanksRoomMember, Long> {
    List<NoThanksRoomMember> findByRoomNoThanksRoomIdOrderBySeatNoAsc(Long roomId);

    void deleteByRoomNoThanksRoomId(Long roomId);

    Optional<NoThanksRoomMember> findByRoomNoThanksRoomIdAndMemberMemberId(Long roomId, Long memberId);

    boolean existsByRoomNoThanksRoomIdAndMemberMemberId(Long roomId, Long memberId);

    List<NoThanksRoomMember> findByMemberMemberIdAndRoomRoomStatusInOrderByModifiedAtDescNoThanksRoomMemberIdDesc(
            Long memberId,
            List<NoThanksRoom.RoomStatus> roomStatuses,
            Pageable pageable
    );
}
