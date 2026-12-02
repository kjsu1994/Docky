package community.chat.service;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.S3Object;
import community.ai.dto.AiChatDto;
import community.ai.service.OllamaChatService;
import community.board.service.S3Service;
import community.chat.entity.ChatMessage;
import community.chat.entity.ChatRoom;
import community.chat.entity.ChatRoomMember;
import community.chat.repository.ChatMessageRepository;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AiChatRoomService {

    private static final String AI_MEMBER_EMAIL = "ai-assistant@system.local";
    private static final String AI_MEMBER_NAME = "AI 도우미";
    private static final String AI_ROOM_TITLE = "AI 도우미";
    private static final String CHAT_OBJECT_PREFIX = "chat/";
    private static final int CHAT_OBJECT_KEY_MAX_LENGTH = 512;
    private static final String AI_SYSTEM_PROMPT =
            "너는 CommunityServer 안에서 동작하는 유능한 AI 도우미야. " +
            "답변은 간결하고 정확하게 하고, 한국어로 자연스럽게 답변해줘.";

    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final OllamaChatService ollamaChatService;
    private final AmazonS3Client amazonS3Client;

    @Value("${cloud.aws.s3.bucket}")
    private String s3Bucket;

    @Autowired(required = false)
    private TransactionOperations transactionOperations;

    @Transactional
    public ChatRoom getOrCreateAiRoom(Member loginMember) {
        return chatRoomRepository.findRoomByMemberIdAndType(loginMember.getMemberId(), ChatRoom.ChatRoomType.AI)
                .map(this::normalizeAiRoom)
                .orElseGet(() -> createAiRoom(loginMember));
    }

    public boolean isAiRoom(ChatRoom room) {
        return room != null && room.getType() == ChatRoom.ChatRoomType.AI;
    }

    public AiReply generateReply(ChatRoom room) {
        // 1단계: 짧은 트랜잭션으로 AI 회원과 최근 대화 메타데이터만 읽고 DB 커넥션을 즉시 반환한다.
        PreparedConversation prepared = txOps().execute(status -> loadConversationSnapshot(room));

        // 2단계: S3 이미지 다운로드 및 Ollama LLM 호출(최대 120초)은 DB 트랜잭션 바깥에서 수행한다.
        List<AiChatDto.Message> conversationMessages = new ArrayList<>(prepared.messages.size());
        for (PreparedMessage item : prepared.messages) {
            List<String> images = item.attachmentObjectKey == null
                    ? List.of()
                    : downloadChatImageAsBase64(item.attachmentObjectKey);
            conversationMessages.add(new AiChatDto.Message(
                    item.role,
                    item.content,
                    images.isEmpty() ? null : images
            ));
        }

        int maxConversationMessages = AiChatDto.CHAT_MESSAGE_COUNT_MAX - 1;
        int fromIndex = Math.max(0, conversationMessages.size() - maxConversationMessages);

        List<AiChatDto.Message> aiMessages = new ArrayList<>();
        aiMessages.add(new AiChatDto.Message("system", AI_SYSTEM_PROMPT, null));
        aiMessages.addAll(conversationMessages.subList(fromIndex, conversationMessages.size()));

        AiChatDto.ChatResponse response = ollamaChatService.chat(new AiChatDto.ChatRequest(
                null,
                aiMessages,
                "",
                false,
                0.7
        ));

        return new AiReply(prepared.aiMember, response.getReply());
    }

    private PreparedConversation loadConversationSnapshot(ChatRoom room) {
        Member aiMember = ensureAiMember();
        if (aiMember.getLevel() != null) {
            aiMember.getLevel().getLevel();
        }
        List<ChatMessage> recentMessages = chatMessageRepository
                .findTop20ByChatRoomChatRoomIdOrderByCreatedAtDescMessageIdDesc(room.getChatRoomId());
        List<ChatMessage> orderedMessages = new ArrayList<>(recentMessages);
        Collections.reverse(orderedMessages);

        List<PreparedMessage> preparedMessages = new ArrayList<>(orderedMessages.size());
        for (ChatMessage chatMessage : orderedMessages) {
            if (chatMessage.getType() == ChatMessage.MessageType.ENTER || chatMessage.getType() == ChatMessage.MessageType.LEAVE) {
                continue;
            }
            String role = isAiSender(chatMessage, aiMember) ? "assistant" : "user";
            String attachmentObjectKey = extractValidRasterImageObjectKey(chatMessage);
            String content = resolveContent(chatMessage);
            preparedMessages.add(new PreparedMessage(role, content, attachmentObjectKey));
        }
        return new PreparedConversation(aiMember, preparedMessages);
    }

    private TransactionOperations txOps() {
        return transactionOperations != null ? transactionOperations : TransactionOperations.withoutTransaction();
    }

    @Transactional
    public AiReply createFailureReply(String message) {
        Member aiMember = ensureAiMember();
        if (aiMember.getLevel() != null) {
            aiMember.getLevel().getLevel();
        }
        return new AiReply(aiMember, message);
    }

    private ChatRoom createAiRoom(Member loginMember) {
        Member aiMember = ensureAiMember();

        ChatRoom room = chatRoomRepository.save(ChatRoom.builder()
                .title(AI_ROOM_TITLE)
                .type(ChatRoom.ChatRoomType.AI)
                .build());

        chatRoomMemberRepository.save(ChatRoomMember.builder()
                .chatRoom(room)
                .member(loginMember)
                .build());
        chatRoomMemberRepository.save(ChatRoomMember.builder()
                .chatRoom(room)
                .member(aiMember)
                .build());

        return room;
    }

    private ChatRoom normalizeAiRoom(ChatRoom room) {
        if (room != null && !AI_ROOM_TITLE.equals(room.getTitle())) {
            room.setTitle(AI_ROOM_TITLE);
        }
        return room;
    }

    private Member ensureAiMember() {
        Optional<Member> found = memberRepository.findByEmail(AI_MEMBER_EMAIL);
        if (found.isPresent()) {
            Member member = found.get();
            if (!AI_MEMBER_NAME.equals(member.getName())) {
                member.setName(AI_MEMBER_NAME);
            }
            return member;
        }

        Member member = new Member();
        member.setEmail(AI_MEMBER_EMAIL);
        member.setName(AI_MEMBER_NAME);
        member.setPassword(passwordEncoder.encode("ai-assistant-system-password"));
        member.setAuthProvider(Member.AuthProvider.LOCAL);
        member.setRoles(new ArrayList<>(List.of("ROLE_USER")));
        member.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
        return memberRepository.save(member);
    }

    private boolean isAiSender(ChatMessage chatMessage, Member aiMember) {
        return chatMessage.getSender() != null &&
                Objects.equals(chatMessage.getSender().getMemberId(), aiMember.getMemberId());
    }

    private String resolveContent(ChatMessage chatMessage) {
        if (chatMessage.getType() == ChatMessage.MessageType.FILE) {
            if (isRasterImageAttachment(chatMessage)) {
                return chatMessage.getAttachmentName() != null && !chatMessage.getAttachmentName().isBlank()
                        ? "첨부 이미지: " + chatMessage.getAttachmentName()
                        : "첨부 이미지";
            }
            return chatMessage.getAttachmentName() != null && !chatMessage.getAttachmentName().isBlank()
                    ? "첨부 파일: " + chatMessage.getAttachmentName()
                    : (chatMessage.getMessage() == null ? "" : chatMessage.getMessage());
        }
        return chatMessage.getMessage() == null ? "" : chatMessage.getMessage();
    }

    private String extractValidRasterImageObjectKey(ChatMessage chatMessage) {
        if (chatMessage.getType() != ChatMessage.MessageType.FILE || !isRasterImageAttachment(chatMessage)) {
            return null;
        }
        String objectKey = extractObjectKey(chatMessage.getAttachmentUrl());
        return isValidChatObjectKey(objectKey) ? objectKey : null;
    }

    private List<String> downloadChatImageAsBase64(String objectKey) {
        try (S3Object s3Object = amazonS3Client.getObject(s3Bucket, objectKey)) {
            InputStream inputStream = s3Object.getObjectContent();
            try (inputStream;
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = inputStream.read(buffer)) >= 0) {
                    outputStream.write(buffer, 0, read);
                }
                return List.of(Base64.getEncoder().encodeToString(outputStream.toByteArray()));
            }
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private boolean isRasterImageAttachment(ChatMessage chatMessage) {
        String contentType = chatMessage.getAttachmentContentType();
        String fileName = chatMessage.getAttachmentName();
        return S3Service.isAllowedRasterImageContentType(contentType)
                || S3Service.isAllowedRasterImageFileName(fileName);
    }

    private String extractObjectKey(String attachmentUrl) {
        if (attachmentUrl == null || attachmentUrl.isBlank()) {
            return null;
        }

        try {
            URI uri = URI.create(attachmentUrl);
            String query = uri.getRawQuery();
            if (query == null || query.isBlank()) {
                return null;
            }
            for (String part : query.split("&")) {
                String[] pair = part.split("=", 2);
                if (pair.length == 2 && "path".equals(pair[0])) {
                    return URLDecoder.decode(pair[1], StandardCharsets.UTF_8);
                }
            }
            return null;
        } catch (Exception ex) {
            return null;
        }
    }

    private boolean isValidChatObjectKey(String objectKey) {
        return objectKey != null
                && !objectKey.isBlank()
                && objectKey.length() <= CHAT_OBJECT_KEY_MAX_LENGTH
                && objectKey.startsWith(CHAT_OBJECT_PREFIX)
                && !objectKey.contains("..")
                && !objectKey.contains("\\")
                && !objectKey.startsWith("/");
    }

    @Getter
    @AllArgsConstructor
    public static class AiReply {
        private Member aiMember;
        private String message;
    }

    private static class PreparedConversation {
        private final Member aiMember;
        private final List<PreparedMessage> messages;

        private PreparedConversation(Member aiMember, List<PreparedMessage> messages) {
            this.aiMember = aiMember;
            this.messages = messages;
        }
    }

    private static class PreparedMessage {
        private final String role;
        private final String content;
        private final String attachmentObjectKey;

        private PreparedMessage(String role, String content, String attachmentObjectKey) {
            this.role = role;
            this.content = content;
            this.attachmentObjectKey = attachmentObjectKey;
        }
    }
}
