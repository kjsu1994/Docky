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
import community.realtime.RealtimeFanoutPublisher;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionOperations;

import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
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
        when(context.chatMessageRepository.saveAndFlush(any(ChatMessage.class))).thenAnswer(invocation -> {
            ChatMessage saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "messageId", 101L);
            return saved;
        });

        context.chatService.sendAndSaveMessage(talk("  안녕하세요  "));

        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(context.chatMessageRepository).saveAndFlush(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getMessage()).isEqualTo("안녕하세요");
        assertThat(messageCaptor.getValue().getType()).isEqualTo(ChatMessage.MessageType.TALK);
        verify(context.chatRoomMemberRepository).touchRoomActivity(eq(3L), any());
        verify(context.chatRoomMemberRepository).incrementUnreadCountForRoomExceptSender(3L, 7L);
        ArgumentCaptor<ChatMessageDto> payloadCaptor = ArgumentCaptor.forClass(ChatMessageDto.class);
        verify(context.realtimeFanoutPublisher).convertAndSend(eq("/sub/chat/room/3"), payloadCaptor.capture());
        assertThat(payloadCaptor.getValue().getMessage()).isEqualTo("안녕하세요");
        assertThat(payloadCaptor.getValue().getMessageId()).isNotNull();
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

    @Test
    void sendAndSaveMessageAcceptsOnlyChatAttachmentProxyUrls() {
        TestContext context = testContext();
        when(context.chatRoomRepository.findById(3L)).thenReturn(Optional.of(context.room));
        when(context.memberService.findVerifiedMember(7L)).thenReturn(context.member);
        when(context.chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(3L, 7L))
                .thenReturn(Optional.of(ChatRoomMember.builder().chatRoom(context.room).member(context.member).build()));
        when(context.chatMessageRepository.saveAndFlush(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));

        context.chatService.sendAndSaveMessage(fileMessage(
                "/api/chat/file/download?path=chat%2Fimage.png&name=image.png",
                "image.png",
                "image/png"
        ));

        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(context.chatMessageRepository).saveAndFlush(messageCaptor.capture());
        assertThat(messageCaptor.getValue().getAttachmentUrl())
                .isEqualTo("/api/chat/file/view?path=chat%2Fimage.png");
    }

    @Test
    void sendAndSaveMessageInAiRoomQueuesReplyAfterCommitAndReleasesRoomLock() {
        TestContext context = testContext();
        when(context.chatRoomRepository.findById(3L)).thenReturn(Optional.of(context.aiRoom));
        when(context.memberService.findVerifiedMember(7L)).thenReturn(context.member);
        when(context.chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(3L, 7L))
                .thenReturn(Optional.of(ChatRoomMember.builder().chatRoom(context.aiRoom).member(context.member).build()));
        when(context.chatMessageRepository.saveAndFlush(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(context.aiChatRoomService.isAiRoom(context.aiRoom)).thenReturn(true);
        when(context.valueOperations.setIfAbsent(
                eq("chat:ai:reply:lock:3"),
                eq("LOCKED"),
                eq(150L),
                eq(TimeUnit.SECONDS)
        )).thenReturn(true);
        when(context.aiChatRoomService.generateReply(context.aiRoom))
                .thenReturn(new AiChatRoomService.AiReply(context.aiMember, "도움말입니다."));

        context.chatService.sendAndSaveMessage(talk("AI야 도와줘"));

        verify(context.aiChatRoomService).generateReply(context.aiRoom);
        verify(context.redisTemplate).delete("chat:ai:reply:lock:3");
        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(context.chatMessageRepository, times(2)).saveAndFlush(messageCaptor.capture());
        assertThat(messageCaptor.getAllValues())
                .extracting(ChatMessage::getMessage)
                .containsExactly("AI야 도와줘", "도움말입니다.");
        assertThat(messageCaptor.getAllValues().get(1).getSender().getMemberId()).isEqualTo(42L);
    }

    @Test
    void sendAndSaveMessageInAiRoomSkipsProviderWhenReplyLockIsBusy() {
        TestContext context = testContext();
        when(context.chatRoomRepository.findById(3L)).thenReturn(Optional.of(context.aiRoom));
        when(context.memberService.findVerifiedMember(7L)).thenReturn(context.member);
        when(context.chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(3L, 7L))
                .thenReturn(Optional.of(ChatRoomMember.builder().chatRoom(context.aiRoom).member(context.member).build()));
        when(context.chatMessageRepository.saveAndFlush(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(context.aiChatRoomService.isAiRoom(context.aiRoom)).thenReturn(true);
        when(context.valueOperations.setIfAbsent(
                eq("chat:ai:reply:lock:3"),
                eq("LOCKED"),
                eq(150L),
                eq(TimeUnit.SECONDS)
        )).thenReturn(false);
        when(context.aiChatRoomService.createFailureReply("이전 질문에 답변 중입니다. 답변이 도착한 뒤 다시 보내주세요."))
                .thenReturn(new AiChatRoomService.AiReply(context.aiMember, "이전 질문에 답변 중입니다. 답변이 도착한 뒤 다시 보내주세요."));

        context.chatService.sendAndSaveMessage(talk("추가 질문"));

        verify(context.aiChatRoomService, never()).generateReply(any(ChatRoom.class));
        verify(context.redisTemplate, never()).delete("chat:ai:reply:lock:3");
        ArgumentCaptor<ChatMessage> messageCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(context.chatMessageRepository, times(2)).saveAndFlush(messageCaptor.capture());
        assertThat(messageCaptor.getAllValues())
                .extracting(ChatMessage::getMessage)
                .containsExactly(
                        "추가 질문",
                        "이전 질문에 답변 중입니다. 답변이 도착한 뒤 다시 보내주세요."
                );
    }

    @Test
    void sendAndSaveMessageRejectsNonChatAttachmentUrls() {
        TestContext context = testContext();

        assertThatThrownBy(() -> context.chatService.sendAndSaveMessage(fileMessage(
                "https://tracker.example/pixel.png",
                "pixel.png",
                "image/png"
        ))).isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));

        assertThatThrownBy(() -> context.chatService.sendAndSaveMessage(fileMessage(
                "/api/image/view?path=editor%2Fimage.png",
                "image.png",
                "image/png"
        ))).isInstanceOfSatisfying(BusinessLogicException.class, exception ->
                assertThat(exception.getExceptionCode()).isEqualTo(ExceptionCode.INVALID_INPUT_VALUE));

        assertThatThrownBy(() -> context.chatService.sendAndSaveMessage(fileMessage(
                "/api/chat/file/view?path=chat%2F..%2Fsecret.png",
                "secret.png",
                "image/png"
        ))).isInstanceOfSatisfying(BusinessLogicException.class, exception ->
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

    private ChatMessageDto fileMessage(String fileUrl, String fileName, String contentType) {
        return ChatMessageDto.builder()
                .roomId(3L)
                .senderId(7L)
                .type(ChatMessage.MessageType.FILE)
                .fileUrl(fileUrl)
                .fileName(fileName)
                .fileContentType(contentType)
                .fileSize(1024L)
                .build();
    }

    private TestContext testContext() {
        ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
        ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
        MemberService memberService = mock(MemberService.class);
        RealtimeFanoutPublisher realtimeFanoutPublisher = mock(RealtimeFanoutPublisher.class);
        ChatRoomMemberRepository chatRoomMemberRepository = mock(ChatRoomMemberRepository.class);
        AiChatRoomService aiChatRoomService = mock(AiChatRoomService.class);
        RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, Object> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        Executor directExecutor = Runnable::run;
        TransactionOperations transactionOperations = new TransactionOperations() {
            @Override
            public <T> T execute(TransactionCallback<T> action) throws TransactionException {
                return action.doInTransaction(mock(TransactionStatus.class));
            }
        };
        ChatRoom room = ChatRoom.builder()
                .title("운영 회의")
                .type(ChatRoom.ChatRoomType.GROUP)
                .build();
        ReflectionTestUtils.setField(room, "chatRoomId", 3L);
        ChatRoom aiRoom = ChatRoom.builder()
                .title("AI 도우미")
                .type(ChatRoom.ChatRoomType.AI)
                .build();
        ReflectionTestUtils.setField(aiRoom, "chatRoomId", 3L);
        Member member = new Member();
        member.setMemberId(7L);
        member.setEmail("chat-user@test.com");
        member.setName("채팅 사용자");
        Member aiMember = new Member();
        aiMember.setMemberId(42L);
        aiMember.setEmail("ai-assistant@system.local");
        aiMember.setName("AI 도우미");

        ChatService chatService = new ChatService(
                chatMessageRepository,
                chatRoomRepository,
                memberService,
                realtimeFanoutPublisher,
                chatRoomMemberRepository,
                aiChatRoomService,
                redisTemplate,
                directExecutor,
                transactionOperations
        );

        return new TestContext(
                chatService,
                chatMessageRepository,
                chatRoomRepository,
                memberService,
                realtimeFanoutPublisher,
                chatRoomMemberRepository,
                aiChatRoomService,
                redisTemplate,
                valueOperations,
                room,
                aiRoom,
                member,
                aiMember
        );
    }

    private static class TestContext {
        private final ChatService chatService;
        private final ChatMessageRepository chatMessageRepository;
        private final ChatRoomRepository chatRoomRepository;
        private final MemberService memberService;
        private final RealtimeFanoutPublisher realtimeFanoutPublisher;
        private final ChatRoomMemberRepository chatRoomMemberRepository;
        private final AiChatRoomService aiChatRoomService;
        private final RedisTemplate<String, Object> redisTemplate;
        private final ValueOperations<String, Object> valueOperations;
        private final ChatRoom room;
        private final ChatRoom aiRoom;
        private final Member member;
        private final Member aiMember;

        private TestContext(ChatService chatService,
                            ChatMessageRepository chatMessageRepository,
                            ChatRoomRepository chatRoomRepository,
                            MemberService memberService,
                            RealtimeFanoutPublisher realtimeFanoutPublisher,
                            ChatRoomMemberRepository chatRoomMemberRepository,
                            AiChatRoomService aiChatRoomService,
                            RedisTemplate<String, Object> redisTemplate,
                            ValueOperations<String, Object> valueOperations,
                            ChatRoom room,
                            ChatRoom aiRoom,
                            Member member,
                            Member aiMember) {
            this.chatService = chatService;
            this.chatMessageRepository = chatMessageRepository;
            this.chatRoomRepository = chatRoomRepository;
            this.memberService = memberService;
            this.realtimeFanoutPublisher = realtimeFanoutPublisher;
            this.chatRoomMemberRepository = chatRoomMemberRepository;
            this.aiChatRoomService = aiChatRoomService;
            this.redisTemplate = redisTemplate;
            this.valueOperations = valueOperations;
            this.room = room;
            this.aiRoom = aiRoom;
            this.member = member;
            this.aiMember = aiMember;
        }
    }
}
