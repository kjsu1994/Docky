package community.chat.service;

import community.chat.dto.ChatMessageDto;
import community.chat.entity.ChatMessage;
import community.chat.entity.ChatRoom;
import community.chat.entity.ChatRoomMember;
import community.chat.repository.ChatMessageRepository;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatServiceTest {

    @Test
    void sendAndSaveMessageTrimsTalkAndRequiresRoomMembership() {
        TestContext context = testContext();
        when(context.chatRoomRepository.findById(3L)).thenReturn(Optional.of(context.room));
        when(context.memberService.findVerifiedMember(7L)).thenReturn(context.member);
        when(context.chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(3L, 7L))
                .thenReturn(Optional.of(ChatRoomMember.builder().chatRoom(context.room).member(context.member).build()));
        when(context.chatMessageRepository.saveAndFlush(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        context.chatService.sendAndSaveMessage(talk("  안녕하세요  "));

        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(context.chatMessageRepository).saveAndFlush(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getMessage()).isEqualTo("안녕하세요");
        assertThat(messageCaptor.getValue().getType()).isEqualTo(ChatMessage.MessageType.TALK);
        verify(context.chatRoomMemberRepository).incrementUnreadCountForRoomExceptSender(3L, 7L);
        verify(context.redisPublisher).publish(any(), any(ChatMessageDto.class));
    }

    @Test
    void sendAndSaveMessageWithPrincipalEmailOverridesPayloadSenderId() {
        TestContext context = testContext();
        when(context.memberService.findActiveMemberByEmail("chat-user@test.com")).thenReturn(context.member);
        when(context.chatRoomRepository.findById(3L)).thenReturn(Optional.of(context.room));
        when(context.chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(3L, 7L))
                .thenReturn(Optional.of(ChatRoomMember.builder().chatRoom(context.room).member(context.member).build()));
        when(context.chatMessageRepository.saveAndFlush(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ChatMessageDto message = talk("authenticated message");
        message.setSenderId(999L);

        context.chatService.sendAndSaveMessage(message, "chat-user@test.com");

        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(context.chatMessageRepository).saveAndFlush(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getSender().getMemberId()).isEqualTo(7L);
        verify(context.memberService, never()).findVerifiedMember(999L);
        verify(context.chatRoomMemberRepository).findByChatRoomChatRoomIdAndMemberMemberId(3L, 7L);
    }

    @Test
    void sendAndSaveMessageRejectsNonMemberSender() {
        TestContext context = testContext();
        when(context.chatRoomRepository.findById(3L)).thenReturn(Optional.of(context.room));
        when(context.memberService.findVerifiedMember(7L)).thenReturn(context.member);
        when(context.chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(3L, 7L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> context.chatService.sendAndSaveMessage(talk("안녕하세요")))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.ACCESS_DENIED));
        verify(context.chatMessageRepository, never()).saveAndFlush(any());
    }

    @Test
    void sendAndSaveMessageRejectsBlankTalkMessage() {
        TestContext context = testContext();

        assertThatThrownBy(() -> context.chatService.sendAndSaveMessage(talk("   ")))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
        verify(context.chatMessageRepository, never()).saveAndFlush(any());
    }

    @Test
    void sendAndSaveMessageRejectsTooLongTalkMessage() {
        TestContext context = testContext();

        assertThatThrownBy(() -> context.chatService.sendAndSaveMessage(talk("a".repeat(2001))))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
        verify(context.chatMessageRepository, never()).saveAndFlush(any());
    }

    @Test
    void sendAndSaveMessageRequiresFileMetadataForFileMessage() {
        TestContext context = testContext();
        ChatMessageDto fileMessage = ChatMessageDto.builder()
                .roomId(3L)
                .senderId(7L)
                .type(ChatMessage.MessageType.FILE)
                .fileName("report.pdf")
                .build();

        assertThatThrownBy(() -> context.chatService.sendAndSaveMessage(fileMessage))
                .isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                        assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));
        verify(context.chatMessageRepository, never()).saveAndFlush(any());
    }

    private ChatMessageDto talk(String message) {
        return ChatMessageDto.builder()
                .roomId(3L)
                .senderId(7L)
                .message(message)
                .type(ChatMessage.MessageType.TALK)
                .build();
    }

    private TestContext testContext() {
        ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
        ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
        MemberService memberService = mock(MemberService.class);
        RedisPublisher redisPublisher = mock(RedisPublisher.class);
        RedisSubscriber redisSubscriber = mock(RedisSubscriber.class);
        RedisMessageListenerContainer redisMessageListener = mock(RedisMessageListenerContainer.class);
        ChatRoomMemberRepository chatRoomMemberRepository = mock(ChatRoomMemberRepository.class);
        AiChatRoomService aiChatRoomService = mock(AiChatRoomService.class);
        ChatRoom room = ChatRoom.builder()
                .title("운영 회의")
                .type(ChatRoom.ChatRoomType.GROUP)
                .build();
        ReflectionTestUtils.setField(room, "chatRoomId", 3L);
        Member member = new Member();
        member.setMemberId(7L);
        member.setEmail("chat-user@test.com");
        member.setName("채팅 사용자");

        ChatService chatService = new ChatService(
                chatMessageRepository,
                chatRoomRepository,
                memberService,
                redisPublisher,
                redisSubscriber,
                redisMessageListener,
                chatRoomMemberRepository,
                aiChatRoomService
        );

        return new TestContext(
                chatService,
                chatMessageRepository,
                chatRoomRepository,
                memberService,
                redisPublisher,
                chatRoomMemberRepository,
                room,
                member
        );
    }

    private static class TestContext {
        private final ChatService chatService;
        private final ChatMessageRepository chatMessageRepository;
        private final ChatRoomRepository chatRoomRepository;
        private final MemberService memberService;
        private final RedisPublisher redisPublisher;
        private final ChatRoomMemberRepository chatRoomMemberRepository;
        private final ChatRoom room;
        private final Member member;

        private TestContext(ChatService chatService,
                            ChatMessageRepository chatMessageRepository,
                            ChatRoomRepository chatRoomRepository,
                            MemberService memberService,
                            RedisPublisher redisPublisher,
                            ChatRoomMemberRepository chatRoomMemberRepository,
                            ChatRoom room,
                            Member member) {
            this.chatService = chatService;
            this.chatMessageRepository = chatMessageRepository;
            this.chatRoomRepository = chatRoomRepository;
            this.memberService = memberService;
            this.redisPublisher = redisPublisher;
            this.chatRoomMemberRepository = chatRoomMemberRepository;
            this.room = room;
            this.member = member;
        }
    }
}
