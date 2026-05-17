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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RequiredArgsConstructor
@Service
public class ChatService {
    private static final ZoneId CHAT_ZONE_ID = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter CHAT_TIME_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final ChatMessageRepository chatMessageRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final MemberService memberService;
    private final RedisPublisher redisPublisher;
    private final RedisSubscriber redisSubscriber;
    private final RedisMessageListenerContainer redisMessageListener;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final AiChatRoomService aiChatRoomService;

    private final Map<Long, ChannelTopic> topics = new HashMap<>();

    private String formatChatCreatedAt(LocalDateTime createdAt) {
        LocalDateTime target = createdAt != null ? createdAt : LocalDateTime.now();
        return target.atZone(CHAT_ZONE_ID).toOffsetDateTime().format(CHAT_TIME_FORMATTER);
    }

    @Transactional
    public void leaveChatRoom(Long roomId, Member member) {
        log.info("채팅방 나가기 시도: room={}, member={}", roomId, member.getMemberId());

        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));

        ChatRoomMember roomMember = chatRoomMemberRepository
                .findByChatRoomChatRoomIdAndMemberMemberId(roomId, member.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));

        chatRoomMemberRepository.delete(roomMember);

        ChatMessageDto leaveMessage = ChatMessageDto.builder()
                .roomId(room.getChatRoomId())
                .senderId(member.getMemberId())
                .senderName(member.getName())
                .message(member.getName() + "님이 나갔습니다.")
                .type(ChatMessage.MessageType.LEAVE)
                .createdAt(OffsetDateTime.now(CHAT_ZONE_ID).format(CHAT_TIME_FORMATTER))
                .build();

        ChannelTopic topic = ensureTopic(roomId);
        redisPublisher.publish(topic, leaveMessage);
    }

    @Transactional(readOnly = true)
    public Page<ChatMessageDto> getMessages(Long roomId, Pageable pageable) {
        Page<ChatMessage> messagePage = chatMessageRepository
                .findByChatRoomChatRoomIdOrderByCreatedAtDesc(roomId, pageable);

        return messagePage.map(msg -> ChatMessageDto.builder()
                .roomId(msg.getChatRoom().getChatRoomId())
                .senderId(msg.getSender().getMemberId())
                .senderName(msg.getSender().getName())
                .message(msg.getMessage())
                .type(msg.getType())
                .createdAt(formatChatCreatedAt(msg.getCreatedAt()))
                .fileUrl(msg.getAttachmentUrl())
                .fileName(msg.getAttachmentName())
                .fileContentType(msg.getAttachmentContentType())
                .fileSize(msg.getAttachmentSize())
                .fileImage(isImageAttachment(msg.getAttachmentContentType(), msg.getAttachmentName()))
                .build());
    }

    @Transactional
    public void sendAndSaveMessage(ChatMessageDto messageDto) {
        ChatRoom room = chatRoomRepository.findById(messageDto.getRoomId())
                .orElseThrow(() -> new RuntimeException("채팅방을 찾을 수 없습니다."));
        Member sender = memberService.findVerifiedMember(messageDto.getSenderId());

        ChatMessage savedMessage = saveMessageEntity(room, sender, messageDto);
        publishSavedMessage(room, sender, savedMessage, messageDto);

        if (shouldGenerateAiReply(room, sender, savedMessage)) {
            AiChatRoomService.AiReply aiReply;
            try {
                aiReply = aiChatRoomService.generateReply(room);
            } catch (BusinessLogicException ex) {
                log.error("AI reply generation failed. roomId={}, senderId={}", room.getChatRoomId(), sender.getMemberId(), ex);
                aiReply = aiChatRoomService.createFailureReply(
                        "AI 응답 생성에 실패했습니다. 현재 로컬 Ollama 모델 메모리가 부족하거나 설정에 문제가 있습니다."
                );
            } catch (Exception ex) {
                log.error("Unexpected AI reply generation failure. roomId={}, senderId={}", room.getChatRoomId(), sender.getMemberId(), ex);
                aiReply = aiChatRoomService.createFailureReply(
                        "AI 응답 생성 중 오류가 발생했습니다. 잠시 후 다시 시도해주세요."
                );
            }

            ChatMessageDto assistantDto = ChatMessageDto.builder()
                    .roomId(room.getChatRoomId())
                    .senderId(aiReply.getAiMember().getMemberId())
                    .message(aiReply.getMessage())
                    .type(ChatMessage.MessageType.TALK)
                    .build();
            ChatMessage assistantMessage = saveMessageEntity(room, aiReply.getAiMember(), assistantDto);
            publishSavedMessage(room, aiReply.getAiMember(), assistantMessage, assistantDto);
        }
    }

    private boolean shouldGenerateAiReply(ChatRoom room, Member sender, ChatMessage chatMessage) {
        return aiChatRoomService.isAiRoom(room)
                && chatMessage.getType() == ChatMessage.MessageType.TALK
                && sender.getEmail() != null
                && !sender.getEmail().equalsIgnoreCase("ai-assistant@system.local");
    }

    private ChatMessage saveMessageEntity(ChatRoom room, Member sender, ChatMessageDto messageDto) {
        ChatMessage chatMessage = ChatMessage.builder()
                .type(messageDto.getType())
                .chatRoom(room)
                .sender(sender)
                .message(resolveStoredMessage(messageDto))
                .attachmentUrl(messageDto.getFileUrl())
                .attachmentName(messageDto.getFileName())
                .attachmentContentType(messageDto.getFileContentType())
                .attachmentSize(messageDto.getFileSize())
                .build();
        chatMessage = chatMessageRepository.saveAndFlush(chatMessage);

        List<ChatRoomMember> members = chatRoomMemberRepository.findByChatRoomChatRoomId(room.getChatRoomId());
        for (ChatRoomMember roomMember : members) {
            if (roomMember.getMember().getMemberId() != sender.getMemberId()) {
                roomMember.incrementUnreadCount();
                chatRoomMemberRepository.save(roomMember);
            }
        }
        return chatMessage;
    }

    private void publishSavedMessage(ChatRoom room, Member sender, ChatMessage chatMessage, ChatMessageDto messageDto) {
        messageDto.setCreatedAt(formatChatCreatedAt(chatMessage.getCreatedAt()));
        messageDto.setSenderName(sender.getName());
        messageDto.setMessage(chatMessage.getMessage());
        messageDto.setFileUrl(chatMessage.getAttachmentUrl());
        messageDto.setFileName(chatMessage.getAttachmentName());
        messageDto.setFileContentType(chatMessage.getAttachmentContentType());
        messageDto.setFileSize(chatMessage.getAttachmentSize());
        messageDto.setFileImage(isImageAttachment(chatMessage.getAttachmentContentType(), chatMessage.getAttachmentName()));

        ChannelTopic topic = ensureTopic(room.getChatRoomId());
        redisPublisher.publish(topic, messageDto);
    }

    private String resolveStoredMessage(ChatMessageDto messageDto) {
        if (messageDto.getType() == ChatMessage.MessageType.FILE) {
            if (messageDto.getFileName() != null && !messageDto.getFileName().isBlank()) {
                return messageDto.getFileName();
            }
        }
        return messageDto.getMessage();
    }

    private boolean isImageAttachment(String contentType, String fileName) {
        if (contentType != null && contentType.startsWith("image/")) {
            return true;
        }
        if (fileName == null) {
            return false;
        }
        String lower = fileName.toLowerCase();
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                lower.endsWith(".png") || lower.endsWith(".gif") ||
                lower.endsWith(".webp") || lower.endsWith(".bmp") ||
                lower.endsWith(".svg");
    }

    public void enterChatRoom(Long roomId) {
        ensureTopic(roomId);
    }

    private ChannelTopic ensureTopic(Long roomId) {
        ChannelTopic topic = topics.get(roomId);
        if (topic == null) {
            topic = new ChannelTopic("room_" + roomId);
            redisMessageListener.addMessageListener(redisSubscriber, topic);
            topics.put(roomId, topic);
        }
        return topic;
    }
}
