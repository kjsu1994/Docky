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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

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
    @DisplayName("채팅방 목록 최신 메시지는 생성 시각이 같으면 더 큰 메시지 ID를 우선한다")
    void myRoomsUseMessageIdTieBreakerForLatestMessagePreview() throws Exception {
        Member member = createMember("chat-room-tie-user");
        ChatRoom room = createRoomWithMember(member, 0);
        ChatMessage olderMessage = chatMessageRepository.save(ChatMessage.builder()
                .chatRoom(room)
                .sender(member)
                .type(ChatMessage.MessageType.TALK)
                .message("이전 메시지")
                .build());
        ChatMessage newerMessage = chatMessageRepository.save(ChatMessage.builder()
                .chatRoom(room)
                .sender(member)
                .type(ChatMessage.MessageType.TALK)
                .message("최신 메시지")
                .build());
        LocalDateTime sameCreatedAt = LocalDateTime.of(2026, 6, 2, 12, 0);
        jdbcTemplate.update(
                "update chat_messages set created_at = ?, modified_at = ? where message_id in (?, ?)",
                sameCreatedAt,
                sameCreatedAt,
                olderMessage.getMessageId(),
                newerMessage.getMessageId()
        );

        mockMvc.perform(get("/chat/rooms")
                        .with(SecurityMockMvcRequestPostProcessors.user(member.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].chat_room_id").value(room.getChatRoomId()))
                .andExpect(jsonPath("$[0].last_message").value("최신 메시지"));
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
    @DisplayName("채팅 메시지 내역은 임의 정렬 파라미터를 무시하고 최신순으로 반환한다")
    void messagesIgnoreClientSortParameter() throws Exception {
        Member member = createMember("chat-sort-user");
        ChatRoom room = createRoomWithMember(member, 0);
        ChatMessage olderMessage = chatMessageRepository.save(ChatMessage.builder()
                .chatRoom(room)
                .sender(member)
                .type(ChatMessage.MessageType.TALK)
                .message("older")
                .build());
        ChatMessage newerMessage = chatMessageRepository.save(ChatMessage.builder()
                .chatRoom(room)
                .sender(member)
                .type(ChatMessage.MessageType.TALK)
                .message("newer")
                .build());

        mockMvc.perform(get("/chat/room/{roomId}/messages", room.getChatRoomId())
                        .param("sort", "message,asc")
                        .with(SecurityMockMvcRequestPostProcessors.user(member.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].messageId").value(newerMessage.getMessageId()))
                .andExpect(jsonPath("$.data[1].messageId").value(olderMessage.getMessageId()));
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

    @Test
    @DisplayName("채팅방 목록은 메시지 활동 방을 최신 100개 안으로 복귀시킨다")
    void myRoomsListUsesMessageActivityForRecentRoomCap() throws Exception {
        Member member = createMember("chat-room-activity-user");
        ChatRoom activeRoom = createRoomWithMember(member, 0);
        for (int i = 0; i < 100; i += 1) {
            createRoomWithMember(member, 0);
        }
        LocalDateTime olderActivity = LocalDateTime.of(2026, 6, 1, 10, 0);
        LocalDateTime baselineActivity = LocalDateTime.of(2026, 6, 2, 10, 0);
        LocalDateTime newestActivity = LocalDateTime.of(2026, 6, 2, 11, 0);
        jdbcTemplate.update(
                "update chat_room_members set modified_at = ? where chat_room_id = ?",
                olderActivity,
                activeRoom.getChatRoomId()
        );
        jdbcTemplate.update(
                "update chat_room_members set modified_at = ? where chat_room_id <> ?",
                baselineActivity,
                activeRoom.getChatRoomId()
        );
        chatMessageRepository.save(ChatMessage.builder()
                .chatRoom(activeRoom)
                .sender(member)
                .type(ChatMessage.MessageType.TALK)
                .message("목록으로 복귀한 메시지")
                .build());

        new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                chatRoomMemberRepository.touchRoomActivity(activeRoom.getChatRoomId(), newestActivity));

        mockMvc.perform(get("/chat/rooms")
                        .with(SecurityMockMvcRequestPostProcessors.user(member.getEmail()).roles("USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(100)))
                .andExpect(jsonPath("$[0].chat_room_id").value(activeRoom.getChatRoomId()))
                .andExpect(jsonPath("$[0].last_message").value("목록으로 복귀한 메시지"));
    }

    @Test
    @DisplayName("채팅방 생성은 초대 대상 중복과 생성자를 정규화한다")
    void createRoomDeduplicatesInviteTargetsAndSkipsCreator() throws Exception {
        Member owner = createMember("chat-create-owner");
        Member invitee = createMember("chat-create-invitee");
        String requestBody = "{\"title\":\"팀 채팅\",\"type\":\"GROUP\",\"memberIds\":["
                + owner.getMemberId() + ","
                + invitee.getMemberId() + ","
                + invitee.getMemberId() + ",null]}";

        MvcResult result = mockMvc.perform(post("/chat/room")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody)
                        .with(SecurityMockMvcRequestPostProcessors.user(owner.getEmail()).roles("USER")))
                .andExpect(status().isCreated())
                .andReturn();

        Long roomId = Long.valueOf(result.getResponse().getContentAsString());
        assertThat(chatRoomMemberRepository.findByChatRoomChatRoomId(roomId))
                .extracting(roomMember -> roomMember.getMember().getMemberId())
                .containsExactlyInAnyOrder(owner.getMemberId(), invitee.getMemberId());
    }

    @Test
    @DisplayName("채팅방 생성은 한 번에 초대할 수 있는 대상 수를 제한한다")
    void createRoomRejectsOversizedInviteTargets() throws Exception {
        Member owner = createMember("chat-create-cap-owner");

        mockMvc.perform(post("/chat/room")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"팀 채팅\",\"type\":\"GROUP\",\"memberIds\":[" + memberIdsJson(51) + "]}")
                        .with(SecurityMockMvcRequestPostProcessors.user(owner.getEmail()).roles("USER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("채팅방 생성은 지나치게 긴 제목을 거부한다")
    void createRoomRejectsOversizedTitle() throws Exception {
        Member owner = createMember("chat-create-title-owner");

        mockMvc.perform(post("/chat/room")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"" + "a".repeat(121) + "\",\"type\":\"GROUP\",\"memberIds\":[]}")
                        .with(SecurityMockMvcRequestPostProcessors.user(owner.getEmail()).roles("USER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("채팅방 초대는 한 번에 초대할 수 있는 대상 수를 제한한다")
    void inviteMemberRejectsOversizedInviteTargets() throws Exception {
        Member owner = createMember("chat-invite-cap-owner");
        ChatRoom room = createRoomWithMember(owner, 0);

        mockMvc.perform(post("/chat/room/{roomId}/invite", room.getChatRoomId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[" + memberIdsJson(51) + "]")
                        .with(SecurityMockMvcRequestPostProcessors.user(owner.getEmail()).roles("USER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("채팅방 초대는 방 전체 참여자 수가 100명을 넘지 않게 제한한다")
    void inviteMemberRejectsWhenRoomWouldExceedTotalMemberLimit() throws Exception {
        Member owner = createMember("chat-total-cap-owner");
        ChatRoom room = createRoomWithMember(owner, 0);
        for (int i = 0; i < 99; i += 1) {
            chatRoomMemberRepository.save(ChatRoomMember.builder()
                    .chatRoom(room)
                    .member(createMember("chat-total-cap-member-" + i))
                    .build());
        }
        Member invitee = createMember("chat-total-cap-invitee");

        mockMvc.perform(post("/chat/room/{roomId}/invite", room.getChatRoomId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[" + invitee.getMemberId() + "]")
                        .with(SecurityMockMvcRequestPostProcessors.user(owner.getEmail()).roles("USER")))
                .andExpect(status().isBadRequest());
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

    private String memberIdsJson(int count) {
        StringBuilder builder = new StringBuilder();
        for (int i = 1; i <= count; i += 1) {
            if (i > 1) {
                builder.append(',');
            }
            builder.append(i);
        }
        return builder.toString();
    }
}
