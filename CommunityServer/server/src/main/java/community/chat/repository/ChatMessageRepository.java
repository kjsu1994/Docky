package community.chat.repository;

import community.chat.entity.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    @EntityGraph(attributePaths = {"chatRoom", "sender"})
    Page<ChatMessage> findByChatRoomChatRoomIdOrderByCreatedAtDescMessageIdDesc(Long chatRoomId, Pageable pageable);

    @EntityGraph(attributePaths = {"chatRoom"})
    List<ChatMessage> findTop10ByAttachmentUrlContaining(String attachmentUrlToken);

    List<ChatMessage> findTop20ByChatRoomChatRoomIdOrderByCreatedAtDescMessageIdDesc(Long chatRoomId);

    // 채팅방 목록의 최신 메시지 미리보기는 sender를 사용하지 않으므로 불필요한 Member 조인을 제거한다.
    @Query("select cm from ChatMessage cm " +
            "join fetch cm.chatRoom " +
            "where cm.chatRoom.chatRoomId in :roomIds " +
            "and not exists (" +
            "  select newer.messageId from ChatMessage newer " +
            "  where newer.chatRoom.chatRoomId = cm.chatRoom.chatRoomId " +
            "  and (newer.createdAt > cm.createdAt " +
            "    or (newer.createdAt = cm.createdAt and newer.messageId > cm.messageId))" +
            ")")
    List<ChatMessage> findLatestMessagesByRoomIds(@Param("roomIds") List<Long> roomIds);
}
