package community.chat.repository;

import community.chat.entity.ChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    Page<ChatMessage> findByChatRoomChatRoomIdOrderByCreatedAtDesc(Long chatRoomId, Pageable pageable);
    List<ChatMessage> findTop20ByChatRoomChatRoomIdOrderByCreatedAtDesc(Long chatRoomId);
}
