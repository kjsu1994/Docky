package community.chat.repository;

import community.chat.entity.ChatRoomMember;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ChatRoomMemberRepository extends JpaRepository<ChatRoomMember, Long> {
    List<ChatRoomMember> findByMemberMemberId(Long memberId);

    @Query("select crm from ChatRoomMember crm join fetch crm.chatRoom " +
            "where crm.member.memberId = :memberId " +
            "order by crm.modifiedAt desc, crm.chatRoom.chatRoomId desc, crm.chatRoomMemberId desc")
    List<ChatRoomMember> findRecentRoomsForMember(@Param("memberId") Long memberId, Pageable pageable);

    Optional<ChatRoomMember> findByChatRoomChatRoomIdAndMemberMemberId(Long chatRoomId, Long memberId);

    boolean existsByChatRoomChatRoomIdAndMemberMemberId(Long chatRoomId, Long memberId);

    long countByChatRoomChatRoomId(Long chatRoomId);

    void deleteByChatRoomChatRoomId(Long chatRoomId);

    List<ChatRoomMember> findByChatRoomChatRoomId(Long chatRoomId);

    @Query("select crm.member.memberId from ChatRoomMember crm where crm.chatRoom.chatRoomId = :chatRoomId")
    List<Long> findMemberIdsByChatRoomId(@Param("chatRoomId") Long chatRoomId);

    // 멤버 레벨이 LAZY이므로 채팅방 참여자 목록 조회 시 함께 fetch 해 N+1을 방지한다.
    @Query("select crm from ChatRoomMember crm " +
            "join fetch crm.member m " +
            "left join fetch m.level " +
            "where crm.chatRoom.chatRoomId = :chatRoomId " +
            "order by crm.chatRoomMemberId asc")
    List<ChatRoomMember> findMembersForRoom(@Param("chatRoomId") Long chatRoomId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ChatRoomMember crm " +
            "set crm.modifiedAt = :activityAt " +
            "where crm.chatRoom.chatRoomId = :chatRoomId")
    int touchRoomActivity(@Param("chatRoomId") Long chatRoomId,
                          @Param("activityAt") LocalDateTime activityAt);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ChatRoomMember crm " +
            "set crm.unreadCount = crm.unreadCount + 1 " +
            "where crm.chatRoom.chatRoomId = :chatRoomId " +
            "and crm.member.memberId <> :senderId")
    int incrementUnreadCountForRoomExceptSender(@Param("chatRoomId") Long chatRoomId,
                                                @Param("senderId") Long senderId);

    // 메시지 저장 시 활동 시각 갱신과 발신자 제외 안읽음 카운트 증가를 단일 UPDATE로 통합한다.
    // Hibernate 5 JPQL은 UPDATE 절 CASE 내부 산술식을 허용하지 않아 네이티브 SQL로 실행한다.
    // Spring Data JPA 2.7의 nativeQuery countQuery 자동 파싱 NPE 방지를 위해 countQuery를 명시한다.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "update chat_room_members " +
            "set modified_at = :activityAt, " +
            "unread_count = case when member_id <> :senderId then unread_count + 1 else unread_count end " +
            "where chat_room_id = :chatRoomId",
            countQuery = "select 1",
            nativeQuery = true)
    int touchRoomActivityAndIncrementUnreadExceptSender(@Param("chatRoomId") Long chatRoomId,
                                                        @Param("activityAt") LocalDateTime activityAt,
                                                        @Param("senderId") Long senderId);
}
