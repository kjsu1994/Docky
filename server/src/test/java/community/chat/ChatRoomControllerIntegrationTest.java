package community.chat;

import community.chat.entity.ChatMessage;
import community.chat.entity.ChatRoom;
import community.chat.entity.ChatRoomMember;
import community.chat.repository.ChatMessageRepository;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ChatRoomControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private ChatRoomRepository chatRoomRepository;

    @Autowired
    private ChatRoomMemberRepository chatRoomMemberRepository;

    @Autowired
    private ChatMessageRepository chatMessageRepository;

    @AfterEach
    void tearDown() {
        chatMessageRepository.deleteAll();
        chatRoomMemberRepository.deleteAll();
        chatRoomRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    @DisplayName("참여 중인 채팅방 목록은 최신 메시지와 읽지 않은 수를 함께 반환한다")
    void myRoomsIncludeLatestMessagePreviewAndUnreadCount() throws Exception {
        Member member = createMember("chat-room-user");
        ChatRoom room = createRoomWithMember(member, 3);
        chatMessageRepository.save(ChatMessage.builder()
                .chatRoom(room)
                .sender(member)
                .type(ChatMessage.MessageType.TALK)
                .message("최근 메시지입니다.")
                .build());

        mockMvc.perform(get("/chat/rooms")
                        .with(SecurityMockMvcRequestPostProcessors.user(member.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].chat_room_id").value(room.getChatRoomId()))
                .andExpect(jsonPath("$[0].last_message").value("최근 메시지입니다."))
                .andExpect(jsonPath("$[0].last_message_time", notNullValue()))
                .andExpect(jsonPath("$[0].unread_count").value(3));
    }

    @Test
    @DisplayName("파일 메시지는 채팅방 목록에서 첨부파일로 표시된다")
    void myRoomsUseKoreanFilePreview() throws Exception {
        Member member = createMember("chat-file-preview-user");
        ChatRoom room = createRoomWithMember(member, 0);
        chatMessageRepository.save(ChatMessage.builder()
                .chatRoom(room)
                .sender(member)
                .type(ChatMessage.MessageType.FILE)
                .message("report.pdf")
                .attachmentName("report.pdf")
                .build());

        mockMvc.perform(get("/chat/rooms")
                        .with(SecurityMockMvcRequestPostProcessors.user(member.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].chat_room_id").value(room.getChatRoomId()))
                .andExpect(jsonPath("$[0].last_message").value("첨부파일"));
    }

    @Test
    @DisplayName("참여자가 아닌 사용자는 채팅 메시지 내역을 볼 수 없다")
    void nonMemberCannotReadRoomMessages() throws Exception {
        Member owner = createMember("chat-owner");
        Member outsider = createMember("chat-outsider");
        ChatRoom room = createRoomWithMember(owner, 0);

        mockMvc.perform(get("/chat/room/{roomId}/messages", room.getChatRoomId())
                        .with(SecurityMockMvcRequestPostProcessors.user(outsider.getEmail()).roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("채팅 메시지 내역은 메시지 ID를 포함한다")
    void messagesIncludeMessageIdForClientDeduplication() throws Exception {
        Member member = createMember("chat-message-user");
        ChatRoom room = createRoomWithMember(member, 0);
        ChatMessage savedMessage = chatMessageRepository.save(ChatMessage.builder()
                .chatRoom(room)
                .sender(member)
                .type(ChatMessage.MessageType.TALK)
                .message("중복 방지 확인")
                .build());

        mockMvc.perform(get("/chat/room/{roomId}/messages", room.getChatRoomId())
                        .with(SecurityMockMvcRequestPostProcessors.user(member.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].messageId").value(savedMessage.getMessageId()))
                .andExpect(jsonPath("$.data[0].message").value("중복 방지 확인"));
    }

    @Test
    @DisplayName("Chat message history caps oversized page requests")
    void messagesPageSizeIsCapped() throws Exception {
        Member member = createMember("chat-page-user");
        ChatRoom room = createRoomWithMember(member, 0);
        for (int i = 0; i < 55; i += 1) {
            chatMessageRepository.save(ChatMessage.builder()
                    .chatRoom(room)
                    .sender(member)
                    .type(ChatMessage.MessageType.TALK)
                    .message("message-" + i)
                    .build());
        }

        mockMvc.perform(get("/chat/room/{roomId}/messages", room.getChatRoomId())
                        .param("page", "0")
                        .param("size", "500")
                        .with(SecurityMockMvcRequestPostProcessors.user(member.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(50)))
                .andExpect(jsonPath("$.page_info.size").value(50));
    }

    @Test
    @DisplayName("채팅방 목록은 최신 참여방 100개까지만 반환한다")
    void myRoomsListIsCapped() throws Exception {
        Member member = createMember("chat-room-cap-user");
        for (int i = 0; i < 105; i += 1) {
            createRoomWithMember(member, 0);
        }

        mockMvc.perform(get("/chat/rooms")
                        .with(SecurityMockMvcRequestPostProcessors.user(member.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(100)));
    }

    private ChatRoom createRoomWithMember(Member member, int unreadCount) {
        ChatRoom room = chatRoomRepository.save(ChatRoom.builder()
                .title("운영 회의")
                .type(ChatRoom.ChatRoomType.GROUP)
                .build());
        ChatRoomMember roomMember = ChatRoomMember.builder()
                .chatRoom(room)
                .member(member)
                .build();
        for (int i = 0; i < unreadCount; i += 1) {
            roomMember.incrementUnreadCount();
        }
        chatRoomMemberRepository.save(roomMember);
        return room;
    }

    private Member createMember(String prefix) {
        Member member = new Member();
        member.setEmail(uniqueEmail(prefix));
        member.setName(prefix);
        member.setPassword("encoded-password");
        member.setRoles(List.of("ROLE_USER"));
        return memberRepository.save(member);
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + System.nanoTime() + "@test.com";
    }
}
