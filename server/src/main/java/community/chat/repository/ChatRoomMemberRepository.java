package community.chat.repository;

import community.chat.entity.ChatRoomMember;
import community.chat.entity.ChatRoom;
import community.member.entity.Member;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ChatRoomMemberRepository extends JpaRepository<ChatRoomMember, Long> {
    List<ChatRoomMember> findByMemberMemberId(Long memberId);
    Optional<ChatRoomMember> findByChatRoomChatRoomIdAndMemberMemberId(Long chatRoomId, Long memberId);
    List<ChatRoomMember> findByChatRoomChatRoomId(Long chatRoomId);
}
