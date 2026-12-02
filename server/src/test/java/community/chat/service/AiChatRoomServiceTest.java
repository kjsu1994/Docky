package community.chat.service;

import com.amazonaws.services.s3.AmazonS3Client;
import community.ai.dto.AiChatDto;
import community.ai.service.OllamaChatService;
import community.chat.entity.ChatMessage;
import community.chat.entity.ChatRoom;
import community.chat.repository.ChatMessageRepository;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AiChatRoomServiceTest {

    @Test
    void generateReplyMapsAiSenderByMemberIdValue() {
        ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        OllamaChatService ollamaChatService = mock(OllamaChatService.class);
        AiChatRoomService service = new AiChatRoomService(
                mock(ChatRoomRepository.class),
                mock(ChatRoomMemberRepository.class),
                chatMessageRepository,
                memberRepository,
                mock(PasswordEncoder.class),
                ollamaChatService,
                mock(AmazonS3Client.class)
        );

        ChatRoom room = ChatRoom.builder()
                .title("AI 도우미")
                .type(ChatRoom.ChatRoomType.AI)
                .build();
        ReflectionTestUtils.setField(room, "chatRoomId", 3L);

        Member aiMember = member(1000L, "ai-assistant@system.local", "AI Assistant");
        Member detachedAiSender = member(1000L, "ai-assistant@system.local", "AI 도우미");
        Member user = member(2000L, "chat-user@test.com", "사용자");
        ChatMessage userMessage = talk(room, user, "질문입니다.");
        ChatMessage assistantMessage = talk(room, detachedAiSender, "이전 답변입니다.");

        when(memberRepository.findByEmail("ai-assistant@system.local")).thenReturn(Optional.of(aiMember));
        when(chatMessageRepository.findTop20ByChatRoomChatRoomIdOrderByCreatedAtDescMessageIdDesc(3L))
                .thenReturn(List.of(assistantMessage, userMessage));
        when(ollamaChatService.chat(any(AiChatDto.ChatRequest.class))).thenReturn(
                AiChatDto.ChatResponse.builder().reply("새 답변입니다.").build()
        );

        service.generateReply(room);

        ArgumentCaptor<AiChatDto.ChatRequest> requestCaptor = ArgumentCaptor.forClass(AiChatDto.ChatRequest.class);
        verify(ollamaChatService).chat(requestCaptor.capture());
        List<String> roles = requestCaptor.getValue().getMessages().stream()
                .map(AiChatDto.Message::getRole)
                .collect(Collectors.toList());

        assertThat(roles).containsExactly("system", "user", "assistant");
        assertThat(aiMember.getName()).isEqualTo("AI 도우미");
    }

    @Test
    void generateReplyKeepsMessageCountWithinAiRequestLimit() {
        ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        OllamaChatService ollamaChatService = mock(OllamaChatService.class);
        AiChatRoomService service = new AiChatRoomService(
                mock(ChatRoomRepository.class),
                mock(ChatRoomMemberRepository.class),
                chatMessageRepository,
                memberRepository,
                mock(PasswordEncoder.class),
                ollamaChatService,
                mock(AmazonS3Client.class)
        );

        ChatRoom room = ChatRoom.builder()
                .title("AI")
                .type(ChatRoom.ChatRoomType.AI)
                .build();
        ReflectionTestUtils.setField(room, "chatRoomId", 3L);

        Member aiMember = member(1000L, "ai-assistant@system.local", "AI");
        Member user = member(2000L, "chat-user@test.com", "User");
        List<ChatMessage> recentMessages = java.util.stream.IntStream.iterate(AiChatDto.CHAT_MESSAGE_COUNT_MAX, index -> index - 1)
                .limit(AiChatDto.CHAT_MESSAGE_COUNT_MAX)
                .mapToObj(index -> talk(room, user, "message " + index))
                .collect(Collectors.toList());

        when(memberRepository.findByEmail("ai-assistant@system.local")).thenReturn(Optional.of(aiMember));
        when(chatMessageRepository.findTop20ByChatRoomChatRoomIdOrderByCreatedAtDescMessageIdDesc(3L))
                .thenReturn(recentMessages);
        when(ollamaChatService.chat(any(AiChatDto.ChatRequest.class))).thenReturn(
                AiChatDto.ChatResponse.builder().reply("reply").build()
        );

        service.generateReply(room);

        ArgumentCaptor<AiChatDto.ChatRequest> requestCaptor = ArgumentCaptor.forClass(AiChatDto.ChatRequest.class);
        verify(ollamaChatService).chat(requestCaptor.capture());
        List<AiChatDto.Message> requestMessages = requestCaptor.getValue().getMessages();

        assertThat(requestMessages).hasSize(AiChatDto.CHAT_MESSAGE_COUNT_MAX);
        assertThat(requestMessages.get(0).getRole()).isEqualTo("system");
        assertThat(requestMessages.get(1).getContent()).isEqualTo("message 2");
        assertThat(requestMessages.get(requestMessages.size() - 1).getContent()).isEqualTo("message 20");
    }

    private Member member(Long memberId, String email, String name) {
        Member member = new Member();
        member.setMemberId(memberId);
        member.setEmail(email);
        member.setName(name);
        return member;
    }

    private ChatMessage talk(ChatRoom room, Member sender, String message) {
        return ChatMessage.builder()
                .chatRoom(room)
                .sender(sender)
                .type(ChatMessage.MessageType.TALK)
                .message(message)
                .build();
    }
}
