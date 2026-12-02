package community.chat.service;

import community.board.service.S3Service;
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
import community.member.support.ProfileUrlNormalizer;
import community.realtime.RealtimeFanoutPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

@Slf4j
@RequiredArgsConstructor
@Service
public class ChatService {
    private static final ZoneId CHAT_ZONE_ID = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter CHAT_TIME_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final int TALK_MESSAGE_MAX_LENGTH = 2000;
    private static final int ATTACHMENT_URL_MAX_LENGTH = 1000;
    private static final int ATTACHMENT_TEXT_MAX_LENGTH = 255;
    private static final int ATTACHMENT_OBJECT_KEY_MAX_LENGTH = 512;
    private static final String CHAT_OBJECT_PREFIX = "chat/";
    private static final String CHAT_FILE_VIEW_PATH = "/api/chat/file/view";
    private static final String CHAT_FILE_DOWNLOAD_PATH = "/api/chat/file/download";
    private static final String AI_REPLY_LOCK_PREFIX = "chat:ai:reply:lock:";
    private static final String AI_REPLY_LOCK_VALUE = "LOCKED";
    private static final long AI_REPLY_LOCK_TTL_SECONDS = 150L;
    private static final String AI_REPLY_BUSY_MESSAGE = "이전 질문에 답변 중입니다. 답변이 도착한 뒤 다시 보내주세요.";
    private static final String AI_REPLY_QUEUE_FULL_MESSAGE = "AI 요청이 많아 응답을 시작하지 못했습니다. 잠시 후 다시 보내주세요.";
    private static final List<String> ALLOWED_PUBLIC_ATTACHMENT_HOSTS = List.of(
            "docky.co.kr",
            "www.docky.co.kr",
            "localhost",
            "127.0.0.1",
            "host.docker.internal"
    );

    private final ChatMessageRepository chatMessageRepository;
    private final ChatRoomRepository chatRoomRepository;
    private final MemberService memberService;
    private final RealtimeFanoutPublisher realtimeFanoutPublisher;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final AiChatRoomService aiChatRoomService;
    private final RedisTemplate<String, Object> redisTemplate;
    @Qualifier("chatAiReplyExecutor")
    private final Executor chatAiReplyExecutor;
    private final TransactionOperations transactionOperations;

    private String formatChatCreatedAt(LocalDateTime createdAt) {
        LocalDateTime target = createdAt != null ? createdAt : LocalDateTime.now();
        return target.atZone(CHAT_ZONE_ID).toOffsetDateTime().format(CHAT_TIME_FORMATTER);
    }

    @Transactional
    public void leaveChatRoom(Long roomId, Member member) {
        log.info("채팅방 나가기 시도: room={}, member={}", roomId, member.getMemberId());

        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.CHAT_ROOM_NOT_FOUND));

        ChatRoomMember roomMember = chatRoomMemberRepository
                .findByChatRoomChatRoomIdAndMemberMemberId(roomId, member.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));

        chatRoomMemberRepository.delete(roomMember);

        ChatMessageDto leaveMessage = ChatMessageDto.builder()
                .roomId(room.getChatRoomId())
                .senderId(member.getMemberId())
                .senderName(member.getName())
                .senderProfileUrl(ProfileUrlNormalizer.normalize(member.getProfileUrl()))
                .senderLevel(resolveMemberLevel(member))
                .message(member.getName() + "님이 나갔습니다.")
                .type(ChatMessage.MessageType.LEAVE)
                .createdAt(OffsetDateTime.now(CHAT_ZONE_ID).format(CHAT_TIME_FORMATTER))
                .build();

        realtimeFanoutPublisher.convertAndSend(chatDestinationForRoom(roomId), leaveMessage);
        releaseTopicIfRoomUnused(roomId);
    }

    @Transactional(readOnly = true)
    public Page<ChatMessageDto> getMessages(Long roomId, Pageable pageable) {
        Page<ChatMessage> messagePage = chatMessageRepository
                .findByChatRoomChatRoomIdOrderByCreatedAtDescMessageIdDesc(roomId, pageable);

        return messagePage.map(msg -> ChatMessageDto.builder()
                .messageId(msg.getMessageId())
                .roomId(msg.getChatRoom().getChatRoomId())
                .senderId(msg.getSender().getMemberId())
                .senderName(msg.getSender().getName())
                .senderProfileUrl(ProfileUrlNormalizer.normalize(msg.getSender().getProfileUrl()))
                .senderLevel(resolveMemberLevel(msg.getSender()))
                .message(msg.getMessage())
                .type(msg.getType())
                .createdAt(formatChatCreatedAt(msg.getCreatedAt()))
                .fileUrl(msg.getAttachmentUrl())
                .fileName(msg.getAttachmentName())
                .fileContentType(msg.getAttachmentContentType())
                .fileSize(msg.getAttachmentSize())
                .fileImage(isRasterImageAttachment(msg.getAttachmentContentType(), msg.getAttachmentName()))
                .build());
    }

    @Transactional
    public void sendAndSaveMessage(ChatMessageDto messageDto) {
        normalizeIncomingMessage(messageDto);
        ChatRoom room = chatRoomRepository.findById(messageDto.getRoomId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.CHAT_ROOM_NOT_FOUND));
        Member sender = memberService.findVerifiedMember(messageDto.getSenderId());
        sendAndSaveMessage(room, sender, messageDto);
    }

    @Transactional
    public void sendAndSaveMessage(ChatMessageDto messageDto, String senderEmail) {
        if (senderEmail == null || senderEmail.isBlank()) {
            throw new BusinessLogicException(ExceptionCode.NOT_LOGIN);
        }
        Member sender = memberService.findActiveMemberByEmail(senderEmail);
        if (messageDto != null) {
            messageDto.setSenderId(sender.getMemberId());
        }
        normalizeIncomingMessage(messageDto);
        ChatRoom room = chatRoomRepository.findById(messageDto.getRoomId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.CHAT_ROOM_NOT_FOUND));
        sendAndSaveMessage(room, sender, messageDto);
    }

    private void sendAndSaveMessage(ChatRoom room, Member sender, ChatMessageDto messageDto) {
        verifyRoomMember(room.getChatRoomId(), sender.getMemberId());

        // saveMessageEntity 내부의 @Modifying(clearAutomatically = true) 쿼리가 영속성 컨텍스트를 비우므로
        // LAZY 연관관계인 sender.level은 저장 전에 미리 조회한다.
        Integer senderLevel = resolveMemberLevel(sender);
        ChatMessage savedMessage = saveMessageEntity(room, sender, messageDto);
        publishSavedMessage(room, sender, senderLevel, savedMessage, messageDto);

        if (shouldGenerateAiReply(room, sender, savedMessage)) {
            queueAiReply(room.getChatRoomId(), sender.getMemberId());
        }
    }

    private boolean shouldGenerateAiReply(ChatRoom room, Member sender, ChatMessage chatMessage) {
        return aiChatRoomService.isAiRoom(room)
                && chatMessage.getType() == ChatMessage.MessageType.TALK
                && sender.getEmail() != null
                && !sender.getEmail().equalsIgnoreCase("ai-assistant@system.local");
    }

    private void queueAiReply(Long roomId, Long senderId) {
        Runnable dispatch = () -> dispatchAiReply(roomId, senderId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatch.run();
                }
            });
            return;
        }
        dispatch.run();
    }

    private void dispatchAiReply(Long roomId, Long senderId) {
        try {
            // Ollama 호출(최대 120초) 동안 DB 트랜잭션을 붙잡지 않도록 바깥 트랜잭션 없이 비동기 작업을 실행한다.
            chatAiReplyExecutor.execute(() -> generateAndPublishAiReply(roomId, senderId));
        } catch (RejectedExecutionException ex) {
            log.warn("AI reply executor rejected task. roomId={}, senderId={}", roomId, senderId, ex);
            transactionOperations.executeWithoutResult(status ->
                    publishAiReply(roomId, aiChatRoomService.createFailureReply(AI_REPLY_QUEUE_FULL_MESSAGE)));
        }
    }

    private void generateAndPublishAiReply(Long roomId, Long senderId) {
        ChatRoom room = transactionOperations.execute(status -> chatRoomRepository.findById(roomId).orElse(null));
        if (room == null || !aiChatRoomService.isAiRoom(room)) {
            return;
        }

        AiChatRoomService.AiReply aiReply;
        if (!tryAcquireAiReplyLock(roomId)) {
            transactionOperations.executeWithoutResult(status ->
                    publishAiReply(roomId, aiChatRoomService.createFailureReply(AI_REPLY_BUSY_MESSAGE)));
            return;
        }

        try {
            aiReply = aiChatRoomService.generateReply(room);
        } catch (BusinessLogicException ex) {
            log.error("AI reply generation failed. roomId={}, senderId={}", roomId, senderId, ex);
            aiReply = transactionOperations.execute(status -> aiChatRoomService.createFailureReply(
                    "AI 응답 생성에 실패했습니다. 잠시 후 다시 시도해주세요."
            ));
        } catch (Exception ex) {
            log.error("Unexpected AI reply generation failure. roomId={}, senderId={}", roomId, senderId, ex);
            aiReply = transactionOperations.execute(status -> aiChatRoomService.createFailureReply(
                    "AI 응답 생성 중 오류가 발생했습니다. 잠시 후 다시 시도해주세요."
            ));
        } finally {
            releaseAiReplyLock(roomId);
        }

        final AiChatRoomService.AiReply finalReply = aiReply;
        transactionOperations.executeWithoutResult(status -> publishAiReply(roomId, finalReply));
    }

    private boolean tryAcquireAiReplyLock(Long roomId) {
        try {
            return Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(
                    AI_REPLY_LOCK_PREFIX + roomId,
                    AI_REPLY_LOCK_VALUE,
                    AI_REPLY_LOCK_TTL_SECONDS,
                    TimeUnit.SECONDS
            ));
        } catch (Exception ex) {
            log.warn("AI reply lock acquisition failed. roomId={}", roomId, ex);
            return false;
        }
    }

    private void releaseAiReplyLock(Long roomId) {
        try {
            redisTemplate.delete(AI_REPLY_LOCK_PREFIX + roomId);
        } catch (Exception ex) {
            log.warn("AI reply lock release failed. roomId={}", roomId, ex);
        }
    }

    private void publishAiReply(Long roomId, AiChatRoomService.AiReply aiReply) {
        ChatRoom room = chatRoomRepository.findById(roomId).orElse(null);
        if (room != null) {
            publishAiReply(room, aiReply);
        }
    }

    private void publishAiReply(ChatRoom room, AiChatRoomService.AiReply aiReply) {
        Member aiMember = aiReply.getAiMember();
        Integer aiSenderLevel = resolveMemberLevel(aiMember);
        ChatMessageDto assistantDto = ChatMessageDto.builder()
                .roomId(room.getChatRoomId())
                .senderId(aiMember.getMemberId())
                .message(aiReply.getMessage())
                .type(ChatMessage.MessageType.TALK)
                .build();
        ChatMessage assistantMessage = saveMessageEntity(room, aiMember, assistantDto);
        publishSavedMessage(room, aiMember, aiSenderLevel, assistantMessage, assistantDto);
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

        LocalDateTime activityAt = chatMessage.getCreatedAt() == null
                ? LocalDateTime.now()
                : chatMessage.getCreatedAt();
        chatRoomMemberRepository.touchRoomActivityAndIncrementUnreadExceptSender(
                room.getChatRoomId(),
                activityAt,
                sender.getMemberId()
        );
        return chatMessage;
    }

    private void normalizeIncomingMessage(ChatMessageDto messageDto) {
        if (messageDto == null || messageDto.getRoomId() == null || messageDto.getRoomId() <= 0 ||
                messageDto.getSenderId() == null || messageDto.getSenderId() <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        ChatMessage.MessageType type = messageDto.getType() == null
                ? ChatMessage.MessageType.TALK
                : messageDto.getType();
        if (type == ChatMessage.MessageType.TALK) {
            messageDto.setType(type);
            messageDto.setMessage(normalizeRequiredText(messageDto.getMessage(), TALK_MESSAGE_MAX_LENGTH));
            return;
        }
        if (type == ChatMessage.MessageType.FILE) {
            messageDto.setType(type);
            String rawFileUrl = normalizeRequiredText(messageDto.getFileUrl(), ATTACHMENT_URL_MAX_LENGTH);
            messageDto.setFileName(normalizeRequiredText(messageDto.getFileName(), ATTACHMENT_TEXT_MAX_LENGTH));
            messageDto.setFileContentType(normalizeOptionalText(messageDto.getFileContentType(), ATTACHMENT_TEXT_MAX_LENGTH));
            if (messageDto.getFileSize() != null && messageDto.getFileSize() < 0) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }
            messageDto.setFileUrl(normalizeChatAttachmentUrl(rawFileUrl, messageDto.getFileName(), messageDto.getFileContentType()));
            messageDto.setMessage(messageDto.getFileName());
            return;
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
    }

    private void verifyRoomMember(Long roomId, Long senderId) {
        chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(roomId, senderId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
    }

    private String normalizeRequiredText(String value, int maxLength) {
        String normalized = normalizeOptionalText(value, maxLength);
        if (normalized == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return normalized;
    }

    private String normalizeOptionalText(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isBlank()) {
            return null;
        }
        if (trimmed.length() > maxLength) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return trimmed;
    }

    private String normalizeChatAttachmentUrl(String rawFileUrl, String fileName, String contentType) {
        URI uri;
        try {
            uri = URI.create(rawFileUrl);
        } catch (IllegalArgumentException e) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        if (uri.isAbsolute() && !isAllowedPublicAttachmentHost(uri)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        String path = uri.getRawPath();
        if (!CHAT_FILE_VIEW_PATH.equals(path) && !CHAT_FILE_DOWNLOAD_PATH.equals(path)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        String objectKey = extractQueryParam(uri.getRawQuery(), "path");
        if (!isValidChatObjectKey(objectKey)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }

        String publicPath = isRasterImageAttachment(contentType, fileName)
                ? CHAT_FILE_VIEW_PATH
                : CHAT_FILE_DOWNLOAD_PATH;
        String encodedPath = URLEncoder.encode(objectKey, StandardCharsets.UTF_8);
        if (CHAT_FILE_VIEW_PATH.equals(publicPath)) {
            return publicPath + "?path=" + encodedPath;
        }
        return publicPath + "?path=" + encodedPath
                + "&name=" + URLEncoder.encode(fileName, StandardCharsets.UTF_8);
    }

    private boolean isAllowedPublicAttachmentHost(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"https".equals(scheme) && !"http".equals(scheme)) {
            return false;
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        return ALLOWED_PUBLIC_ATTACHMENT_HOSTS.contains(host);
    }

    private String extractQueryParam(String rawQuery, String name) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return null;
        }
        for (String part : rawQuery.split("&")) {
            int separator = part.indexOf('=');
            String rawName = separator >= 0 ? part.substring(0, separator) : part;
            if (name.equals(urlDecode(rawName))) {
                return separator >= 0 ? urlDecode(part.substring(separator + 1)) : "";
            }
        }
        return null;
    }

    private String urlDecode(String rawValue) {
        try {
            return URLDecoder.decode(rawValue, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private boolean isValidChatObjectKey(String objectKey) {
        return objectKey != null
                && !objectKey.isBlank()
                && objectKey.length() <= ATTACHMENT_OBJECT_KEY_MAX_LENGTH
                && objectKey.startsWith(CHAT_OBJECT_PREFIX)
                && !objectKey.contains("..")
                && !objectKey.contains("\\")
                && !objectKey.startsWith("/")
                && !objectKey.contains("?")
                && !objectKey.contains("#")
                && objectKey.chars().noneMatch(Character::isWhitespace);
    }

    private void publishSavedMessage(ChatRoom room, Member sender, Integer senderLevel, ChatMessage chatMessage, ChatMessageDto messageDto) {
        messageDto.setMessageId(chatMessage.getMessageId());
        messageDto.setCreatedAt(formatChatCreatedAt(chatMessage.getCreatedAt()));
        messageDto.setSenderName(sender.getName());
        messageDto.setSenderProfileUrl(ProfileUrlNormalizer.normalize(sender.getProfileUrl()));
        messageDto.setSenderLevel(senderLevel);
        messageDto.setMessage(chatMessage.getMessage());
        messageDto.setFileUrl(chatMessage.getAttachmentUrl());
        messageDto.setFileName(chatMessage.getAttachmentName());
        messageDto.setFileContentType(chatMessage.getAttachmentContentType());
        messageDto.setFileSize(chatMessage.getAttachmentSize());
        messageDto.setFileImage(isRasterImageAttachment(chatMessage.getAttachmentContentType(), chatMessage.getAttachmentName()));

        realtimeFanoutPublisher.convertAndSend(chatDestinationForRoom(room.getChatRoomId()), messageDto);
    }

    private String resolveStoredMessage(ChatMessageDto messageDto) {
        if (messageDto.getType() == ChatMessage.MessageType.FILE) {
            if (messageDto.getFileName() != null && !messageDto.getFileName().isBlank()) {
                return messageDto.getFileName();
            }
        }
        return messageDto.getMessage();
    }

    private Integer resolveMemberLevel(Member member) {
        if (member == null || member.getLevel() == null) {
            return null;
        }
        return member.getLevel().getLevel();
    }

    private boolean isRasterImageAttachment(String contentType, String fileName) {
        return S3Service.isAllowedRasterImageContentType(contentType)
                || S3Service.isAllowedRasterImageFileName(fileName);
    }

    public void enterChatRoom(Long roomId) {
        // Shared realtime fanout handles chat room delivery; no room-local listener registration is needed here.
    }

    public void releaseTopicIfRoomUnused(Long roomId) {
        // Kept for existing callers; shared fanout does not require dynamic topic cleanup.
    }

    private String chatDestinationForRoom(Long roomId) {
        if (roomId == null || roomId <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return "/sub/chat/room/" + roomId;
    }
}
