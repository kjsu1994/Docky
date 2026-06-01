package community.chat.repository;

import community.chat.entity.ChatRoomMember;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ChatRoomMemberRepository extends JpaRepository<ChatRoomMember, Long> {
    List<ChatRoomMember> findByMemberMemberId(Long memberId);

    @Query("select crm from ChatRoomMember crm join fetch crm.chatRoom " +
            "where crm.member.memberId = :memberId " +
            "order by crm.modifiedAt desc, crm.chatRoom.chatRoomId desc")
    List<ChatRoomMember> findRecentRoomsForMember(@Param("memberId") Long memberId, Pageable pageable);

    Optional<ChatRoomMember> findByChatRoomChatRoomIdAndMemberMemberId(Long chatRoomId, Long memberId);

    boolean existsByChatRoomChatRoomIdAndMemberMemberId(Long chatRoomId, Long memberId);

    List<ChatRoomMember> findByChatRoomChatRoomId(Long chatRoomId);

    @Query("select crm from ChatRoomMember crm join fetch crm.member where crm.chatRoom.chatRoomId = :chatRoomId")
    List<ChatRoomMember> findMembersForRoom(@Param("chatRoomId") Long chatRoomId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ChatRoomMember crm " +
            "set crm.unreadCount = crm.unreadCount + 1 " +
            "where crm.chatRoom.chatRoomId = :chatRoomId " +
            "and crm.member.memberId <> :senderId")
    int incrementUnreadCountForRoomExceptSender(@Param("chatRoomId") Long chatRoomId,
                                                @Param("senderId") Long senderId);
}
