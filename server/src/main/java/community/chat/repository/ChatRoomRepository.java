package community.chat.repository;

import community.chat.entity.ChatRoom;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {
    @Query("select cr " +
            "from ChatRoom cr join cr.chatRoomMembers crm " +
            "where crm.member.memberId = :memberId and cr.type = :roomType")
    Optional<ChatRoom> findRoomByMemberIdAndType(@Param("memberId") Long memberId,
                                                 @Param("roomType") ChatRoom.ChatRoomType roomType);
}
