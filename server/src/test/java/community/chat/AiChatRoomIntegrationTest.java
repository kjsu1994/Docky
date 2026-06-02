package community.chat;

import community.chat.entity.ChatRoom;
import community.chat.entity.ChatRoomMember;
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
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AiChatRoomIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private ChatRoomRepository chatRoomRepository;

    @Autowired
    private ChatRoomMemberRepository chatRoomMemberRepository;

    @AfterEach
    void tearDown() {
        chatRoomMemberRepository.deleteAll();
        chatRoomRepository.deleteAll();
        memberRepository.deleteAll();
    }

    @Test
    @DisplayName("AI 채팅방은 로그인 사용자 기준으로 1개만 생성되고 한국어 표시명으로 재사용된다")
    void aiRoomIsCreatedOncePerMember() throws Exception {
        String email = uniqueEmail("ai-room-user");
        Member member = createMember(email);

        String firstBody = mockMvc.perform(post("/chat/ai/room")
                        .with(SecurityMockMvcRequestPostProcessors.user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long firstRoomId = Long.parseLong(firstBody);

        String secondBody = mockMvc.perform(post("/chat/ai/room")
                        .with(SecurityMockMvcRequestPostProcessors.user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long secondRoomId = Long.parseLong(secondBody);

        assertThat(secondRoomId).isEqualTo(firstRoomId);

        ChatRoom room = chatRoomRepository.findById(firstRoomId).orElseThrow();
        assertThat(room.getType()).isEqualTo(ChatRoom.ChatRoomType.AI);
        assertThat(room.getTitle()).isEqualTo("AI 도우미");

        assertThat(chatRoomMemberRepository.findByChatRoomChatRoomId(firstRoomId)).hasSize(2);
        assertThat(memberRepository.findByEmail("ai-assistant@system.local"))
                .hasValueSatisfying(aiMember -> assertThat(aiMember.getName()).isEqualTo("AI 도우미"));

        long aiRoomCount = chatRoomRepository.findAll().stream()
                .filter(savedRoom -> savedRoom.getType() == ChatRoom.ChatRoomType.AI)
                .count();
        assertThat(aiRoomCount).isEqualTo(1);
    }

    @Test
    @DisplayName("기존 영어 AI 채팅방 제목은 재사용 시 한국어로 보정된다")
    void aiRoomNormalizesLegacyEnglishTitle() throws Exception {
        String email = uniqueEmail("ai-room-legacy-user");
        Member member = createMember(email);
        ChatRoom room = chatRoomRepository.save(ChatRoom.builder()
                .title("AI Assistant")
                .type(ChatRoom.ChatRoomType.AI)
                .build());
        chatRoomMemberRepository.save(ChatRoomMember.builder()
                .chatRoom(room)
                .member(member)
                .build());

        String body = mockMvc.perform(post("/chat/ai/room")
                        .with(SecurityMockMvcRequestPostProcessors.user(email).roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        Long returnedRoomId = Long.parseLong(body);

        assertThat(returnedRoomId).isEqualTo(room.getChatRoomId());
        assertThat(chatRoomRepository.findById(returnedRoomId).orElseThrow().getTitle()).isEqualTo("AI 도우미");
    }

    private Member createMember(String email) {
        Member member = new Member();
        member.setEmail(email);
        member.setName("chat-user");
        member.setPassword("encoded-password");
        member.setRoles(List.of("ROLE_USER"));
        return memberRepository.save(member);
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + System.nanoTime() + "@test.com";
    }
}
