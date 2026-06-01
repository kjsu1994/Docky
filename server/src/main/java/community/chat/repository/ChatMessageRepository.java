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
    Page<ChatMessage> findByChatRoomChatRoomIdOrderByCreatedAtDesc(Long chatRoomId, Pageable pageable);

    List<ChatMessage> findTop20ByChatRoomChatRoomIdOrderByCreatedAtDesc(Long chatRoomId);

    @Query("select cm from ChatMessage cm " +
            "join fetch cm.chatRoom " +
            "join fetch cm.sender " +
            "where cm.chatRoom.chatRoomId in :roomIds " +
            "and cm.createdAt = (" +
            "  select max(cm2.createdAt) from ChatMessage cm2 " +
            "  where cm2.chatRoom.chatRoomId = cm.chatRoom.chatRoomId" +
            ")")
    List<ChatMessage> findLatestMessagesByRoomIds(@Param("roomIds") List<Long> roomIds);
}
