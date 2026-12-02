package community.chat.controller;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.S3Object;
import com.amazonaws.services.s3.model.S3ObjectInputStream;
import community.board.service.S3Service;
import community.chat.dto.ChatMessageDto;
import community.chat.dto.ChatRoomDto;
import community.chat.entity.ChatMessage;
import community.chat.entity.ChatRoom;
import community.chat.entity.ChatRoomMember;
import community.chat.repository.ChatMessageRepository;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.chat.service.AiChatRoomService;
import community.chat.service.ChatService;
import community.common.dto.MultiResponseDto;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.dto.MemberDto;
import community.member.entity.Member;
import community.member.mapper.MemberMapper;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import javax.validation.constraints.Positive;
import javax.validation.Valid;
import javax.validation.constraints.Size;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@RestController
@RequestMapping("/chat")
@Validated
public class ChatRoomController {
    private static final ZoneId CHAT_ZONE_ID = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter CHAT_TIME_FORMATTER = DateTimeFormatter.ISO_OFFSET_DATE_TIME;
    private static final int MESSAGE_PAGE_SIZE_MAX = 50;
    private static final int ROOM_LIST_SIZE_MAX = 100;
    private static final int ROOM_TITLE_LENGTH_MAX = 120;
    private static final int MEMBER_ID_LIST_SIZE_MAX = 50;
    private static final int ROOM_MEMBER_TOTAL_MAX = 100;
    private static final int CHAT_OBJECT_KEY_MAX_LENGTH = 512;
    private static final int CHAT_DOWNLOAD_NAME_MAX_LENGTH = 120;
    private static final int CHAT_DOWNLOAD_EXTENSION_MAX_LENGTH = 20;
    private static final String CHAT_OBJECT_PREFIX = "chat/";

    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final MemberService memberService;
    private final ChatService chatService;
    private final AiChatRoomService aiChatRoomService;
    private final S3Service s3Service;
    private final MemberMapper memberMapper;
    private final AmazonS3Client amazonS3Client;

    @Value("${cloud.aws.s3.bucket}")
    private String s3Bucket;

    /**
     * Chat attachment upload + metadata response for websocket payload construction.
     */
    @PostMapping("/room/{roomId}/file")
    public ResponseEntity<?> uploadChatFile(@Positive @PathVariable("roomId") Long roomId,
                                            @RequestParam("file") MultipartFile file) throws Exception {
        Member loginMember = memberService.loginMemberFindByToken();
        findCurrentRoomMember(roomId, loginMember);

        S3Service.ChatAttachmentInfo attachment = s3Service.uploadChatAttachment(roomId, file);
        String encodedPath = URLEncoder.encode(attachment.getObjectKey(), StandardCharsets.UTF_8);
        String encodedName = URLEncoder.encode(attachment.getOriginalFileName(), StandardCharsets.UTF_8);
        boolean imageFile = isRasterImageAttachment(attachment.getContentType(), attachment.getOriginalFileName());

        String viewUrl = "/api/chat/file/view?path=" + encodedPath;
        String downloadUrl = "/api/chat/file/download?path=" + encodedPath + "&name=" + encodedName;

        return ResponseEntity.ok(Map.of(
                "url", imageFile ? viewUrl : downloadUrl,
                "view_url", viewUrl,
                "download_url", downloadUrl,
                "file_name", attachment.getOriginalFileName(),
                "file_content_type", attachment.getContentType() == null
                        ? MediaType.APPLICATION_OCTET_STREAM_VALUE
                        : attachment.getContentType(),
                "file_size", attachment.getSize(),
                "file_image", imageFile
        ));
    }

    /**
     * Inline preview endpoint for chat attachments.
     */
    @GetMapping("/file/view")
    public ResponseEntity<?> viewChatFile(@RequestParam("path") String path) {
        String objectKey = decodeObjectKey(path);
        verifyCurrentMemberCanAccessChatFile(objectKey);
        if (!isValidChatObjectKey(objectKey)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "잘못된 채팅 첨부파일 경로입니다."));
        }

        try {
            S3Object s3Object = amazonS3Client.getObject(s3Bucket, objectKey);
            long contentLength = s3Object.getObjectMetadata().getContentLength();
            if (contentLength > S3Service.CHAT_FILE_MAX_SIZE) {
                closeQuietly(s3Object);
                return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                        .body(Map.of("message", "梨꾪똿 泥⑤??뚯씪 ?ш린媛 ?덉슜 踰붿쐞瑜?珥덇낵?덉뒿?덈떎."));
            }
            String contentType = resolveRasterImageContentType(s3Object.getObjectMetadata().getContentType(), objectKey);
            if (contentType == null) {
                closeQuietly(s3Object);
                return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                        .body(Map.of("message", "미리보기는 JPG, PNG, GIF, WebP, BMP 이미지만 지원합니다."));
            }
            S3ObjectInputStream inputStream = s3Object.getObjectContent();

            return ResponseEntity.ok()
                    .header("X-Content-Type-Options", "nosniff")
                    .contentType(MediaType.parseMediaType(contentType))
                    .body(new InputStreamResource(inputStream));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("message", "파일을 찾을 수 없습니다."));
        }
    }

    /**
     * Attachment download endpoint with original filename restoration.
     */
    @GetMapping("/file/download")
    public ResponseEntity<?> downloadChatFile(@RequestParam("path") String path,
                                              @RequestParam(value = "name", required = false) String name) {
        String objectKey = decodeObjectKey(path);
        verifyCurrentMemberCanAccessChatFile(objectKey);
        if (!isValidChatObjectKey(objectKey)) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "잘못된 채팅 첨부파일 경로입니다."));
        }

        try {
            S3Object s3Object = amazonS3Client.getObject(s3Bucket, objectKey);
            long contentLength = s3Object.getObjectMetadata().getContentLength();
            if (contentLength > S3Service.CHAT_FILE_MAX_SIZE) {
                closeQuietly(s3Object);
                return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                        .body(Map.of("message", "梨꾪똿 泥⑤??뚯씪 ?ш린媛 ?덉슜 踰붿쐞瑜?珥덇낵?덉뒿?덈떎."));
            }
            S3ObjectInputStream inputStream = s3Object.getObjectContent();
            String contentType = s3Object.getObjectMetadata().getContentType();
            String downloadName = safeDownloadName(name, objectKey);
            String encodedFileName = URLEncoder.encode(downloadName, StandardCharsets.UTF_8)
                    .replaceAll("\\+", "%20");

            return ResponseEntity.ok()
                    .contentType(parseMediaType(contentType))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedFileName)
                    .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(contentLength))
                    .header("X-Content-Type-Options", "nosniff")
                    .body(new InputStreamResource(inputStream));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("message", "파일을 찾을 수 없습니다."));
        }
    }

    private String safeDownloadName(String requestedName, String objectKey) {
        String fallbackName = objectKey == null || !objectKey.contains("/")
                ? "attachment"
                : objectKey.substring(objectKey.lastIndexOf('/') + 1);
        String sourceName = (requestedName == null || requestedName.isBlank()) ? fallbackName : requestedName;
        String normalized = sourceName.replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String baseName = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        String safeName = baseName
                .replaceAll("\\p{Cntrl}+", "_")
                .replaceAll("[\\\\/:*?\"<>|#%&+]", "_")
                .replaceAll("\\s+", "_")
                .trim();
        if (safeName.isBlank() || ".".equals(safeName) || "..".equals(safeName)) {
            return "attachment";
        }
        return truncateDownloadName(safeName);
    }

    private String truncateDownloadName(String fileName) {
        if (fileName.length() <= CHAT_DOWNLOAD_NAME_MAX_LENGTH) {
            return fileName;
        }
        int dotIndex = fileName.lastIndexOf('.');
        int extensionLength = fileName.length() - dotIndex;
        if (dotIndex > 0 && extensionLength > 0 && extensionLength <= CHAT_DOWNLOAD_EXTENSION_MAX_LENGTH) {
            int baseLength = CHAT_DOWNLOAD_NAME_MAX_LENGTH - extensionLength;
            return fileName.substring(0, Math.max(1, baseLength)) + fileName.substring(dotIndex);
        }
        return fileName.substring(0, CHAT_DOWNLOAD_NAME_MAX_LENGTH);
    }

    /**
     * Mark a room as read and reset unread count for the current member.
     */
    @Transactional
    @PatchMapping("/room/{roomId}/read")
    public ResponseEntity<?> readRoom(@Positive @PathVariable("roomId") Long roomId) {
        Member loginMember = memberService.loginMemberFindByToken();
        ChatRoomMember roomMember = findCurrentRoomMember(roomId, loginMember);

        roomMember.resetUnreadCount();
        chatRoomMemberRepository.save(roomMember);

        return ResponseEntity.ok().build();
    }

    /**
     * Get or create the current member's AI assistant room.
     */
    @Transactional
    @PostMapping("/ai/room")
    public ResponseEntity<?> getOrCreateAiRoom() {
        Member loginMember = memberService.loginMemberFindByToken();
        ChatRoom room = aiChatRoomService.getOrCreateAiRoom(loginMember);
        chatService.enterChatRoom(room.getChatRoomId());
        return new ResponseEntity<>(room.getChatRoomId(), HttpStatus.OK);
    }

    /**
     * Create a room and register the creator as a member.
     */
    @Transactional
    @PostMapping("/room")
    public ResponseEntity<?> createRoom(@Valid @RequestBody ChatRoomDto.Post post) {
        Member loginMember = memberService.loginMemberFindByToken();
        String title = normalizeRoomTitle(post == null ? null : post.getTitle());
        List<Long> memberIds = normalizeMemberIds(post == null ? null : post.getMemberIds(), loginMember.getMemberId());
        ChatRoom.ChatRoomType roomType = post == null || post.getType() == null
                ? ChatRoom.ChatRoomType.GROUP
                : post.getType();

        ChatRoom room = ChatRoom.builder()
                .title(title)
                .type(roomType)
                .build();
        ChatRoom savedRoom = chatRoomRepository.save(room);

        List<ChatRoomMember> membersToSave = new ArrayList<>(memberIds.size() + 1);
        membersToSave.add(ChatRoomMember.builder()
                .chatRoom(savedRoom)
                .member(loginMember)
                .build());

        // 초대 대상 회원을 단일 IN 조회로 검증한 뒤 일괄 저장한다.
        for (Member member : memberService.findVerifiedMembers(memberIds)) {
            membersToSave.add(ChatRoomMember.builder()
                    .chatRoom(savedRoom)
                    .member(member)
                    .build());
        }
        chatRoomMemberRepository.saveAll(membersToSave);

        chatService.enterChatRoom(savedRoom.getChatRoomId());

        return new ResponseEntity<>(savedRoom.getChatRoomId(), HttpStatus.CREATED);
    }

    private String normalizeRoomTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "채팅방 제목을 입력해주세요.");
        }
        String trimmed = title.trim();
        if (trimmed.length() > ROOM_TITLE_LENGTH_MAX) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "채팅방 제목은 120자 이하로 입력해주세요.");
        }
        return trimmed;
    }

    /**
     * Invite additional members into a room.
     */
    @Transactional
    @PostMapping("/room/{roomId}/invite")
    public ResponseEntity<?> inviteMember(@Positive @PathVariable("roomId") Long roomId,
                                          @RequestBody @Size(max = MEMBER_ID_LIST_SIZE_MAX) List<@Positive Long> memberIds) {
        Member loginMember = memberService.loginMemberFindByToken();
        findCurrentRoomMember(roomId, loginMember);
        List<Long> normalizedMemberIds = normalizeMemberIds(memberIds, loginMember.getMemberId());
        if (normalizedMemberIds.isEmpty()) {
            return ResponseEntity.ok().build();
        }

        ChatRoom room = chatRoomRepository.findByIdForUpdate(roomId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.CHAT_ROOM_NOT_FOUND));
        // 기존 참여자 ID를 한 번에 조회해 초대 루프 내 중복 확인·회원 조회 N+1을 제거한다.
        Set<Long> existingMemberIds = new HashSet<>(chatRoomMemberRepository.findMemberIdsByChatRoomId(roomId));
        long remainingSlots = ROOM_MEMBER_TOTAL_MAX - existingMemberIds.size();
        List<Long> candidateIds = normalizedMemberIds.stream()
                .filter(memberId -> !existingMemberIds.contains(memberId))
                .collect(Collectors.toList());
        if (candidateIds.isEmpty()) {
            return ResponseEntity.ok().build();
        }
        if (candidateIds.size() > remainingSlots) {
            throw new BusinessLogicException(
                    ExceptionCode.INVALID_INPUT_VALUE,
                    "채팅방은 최대 " + ROOM_MEMBER_TOTAL_MAX + "명까지 참여할 수 있습니다."
            );
        }

        List<ChatRoomMember> newMembers = memberService.findVerifiedMembers(candidateIds).stream()
                .map(member -> ChatRoomMember.builder()
                        .chatRoom(room)
                        .member(member)
                        .build())
                .collect(Collectors.toList());
        chatRoomMemberRepository.saveAll(newMembers);

        return ResponseEntity.ok().build();
    }

    private List<Long> normalizeMemberIds(List<Long> rawMemberIds, Long excludedMemberId) {
        if (rawMemberIds == null || rawMemberIds.isEmpty()) {
            return List.of();
        }
        if (rawMemberIds.size() > MEMBER_ID_LIST_SIZE_MAX) {
            throw new BusinessLogicException(
                    ExceptionCode.INVALID_INPUT_VALUE,
                    "초대 대상은 한 번에 50명까지 선택할 수 있습니다."
            );
        }
        LinkedHashSet<Long> normalized = new LinkedHashSet<>();
        for (Long memberId : rawMemberIds) {
            if (memberId == null || memberId.equals(excludedMemberId)) {
                continue;
            }
            normalized.add(memberId);
        }
        return List.copyOf(normalized);
    }

    /**
     * Rename a room after verifying the current member still belongs to it.
     */
    @Transactional
    @PatchMapping("/room/{roomId}")
    public ResponseEntity<?> updateRoom(@Positive @PathVariable("roomId") Long roomId,
                                        @Valid @RequestBody ChatRoomDto.Patch patch) {
        Member loginMember = memberService.loginMemberFindByToken();
        findCurrentRoomMember(roomId, loginMember);

        ChatRoom room = chatRoomRepository.findByIdForUpdate(roomId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.CHAT_ROOM_NOT_FOUND));
        String title = normalizeRoomTitle(patch == null ? null : patch.getTitle());
        room.setTitle(title);
        ChatRoom savedRoom = chatRoomRepository.save(room);

        return ResponseEntity.ok(ChatRoomDto.Response.builder()
                .chatRoomId(savedRoom.getChatRoomId())
                .title(savedRoom.getTitle())
                .type(savedRoom.getType())
                .build());
    }

    /**
     * Leave the room and broadcast a leave system message.
     */
    @DeleteMapping("/room/{roomId}/leave")
    public ResponseEntity<?> leaveRoom(@Positive @PathVariable("roomId") Long roomId) {
        Member loginMember = memberService.loginMemberFindByToken();
        chatService.leaveChatRoom(roomId, loginMember);
        return ResponseEntity.noContent().build();
    }

    /**
     * Fetch current room members for chat sidebar/member list.
     */
    @Transactional(readOnly = true)
    @GetMapping("/room/{roomId}/members")
    public ResponseEntity<?> getRoomMembers(@Positive @PathVariable("roomId") Long roomId) {
        Member loginMember = memberService.loginMemberFindByToken();
        findCurrentRoomMember(roomId, loginMember);

        List<ChatRoomMember> roomMembers = chatRoomMemberRepository.findMembersForRoom(roomId);
        List<MemberDto.Response> responses = roomMembers.stream()
                .map(rm -> memberMapper.memberToMemberResponse(rm.getMember(), memberMapper.memberLevelToLevelResponse(rm.getMember())))
                .collect(Collectors.toList());

        return new ResponseEntity<>(responses, HttpStatus.OK);
    }

    /**
     * Fetch paged message history for a room.
     */
    @Transactional(readOnly = true)
    @GetMapping("/room/{roomId}/messages")
    public ResponseEntity<?> getMessages(@Positive @PathVariable("roomId") Long roomId,
                                         @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
                                         Pageable pageable) {
        Member loginMember = memberService.loginMemberFindByToken();
        findCurrentRoomMember(roomId, loginMember);

        Page<ChatMessageDto> messagePage = chatService.getMessages(roomId, normalizeMessagePageable(pageable));
        List<ChatMessageDto> messages = messagePage.getContent();

        return new ResponseEntity<>(new MultiResponseDto<>(messages, messagePage), HttpStatus.OK);
    }

    private Pageable normalizeMessagePageable(Pageable pageable) {
        int page = Math.max(0, pageable.getPageNumber());
        int size = Math.min(Math.max(1, pageable.getPageSize()), MESSAGE_PAGE_SIZE_MAX);
        // 채팅 내역은 Repository의 최신순(createdAt/messageId) 정렬로 고정해 임의 sort 쿼리를 받지 않는다.
        return PageRequest.of(page, size);
    }

    /**
     * Fetch rooms that the current member participates in.
     */
    @Transactional(readOnly = true)
    @GetMapping("/rooms")
    public ResponseEntity<List<ChatRoomDto.Response>> getMyRooms() {
        Member loginMember = memberService.loginMemberFindByToken();
        if (loginMember == null) {
            return new ResponseEntity<>(HttpStatus.UNAUTHORIZED);
        }

        List<ChatRoomMember> myRoomMembers = chatRoomMemberRepository.findRecentRoomsForMember(
                loginMember.getMemberId(),
                PageRequest.of(0, ROOM_LIST_SIZE_MAX)
        );
        List<Long> roomIds = myRoomMembers.stream()
                .map(rm -> rm.getChatRoom().getChatRoomId())
                .collect(Collectors.toList());
        Map<Long, ChatMessage> latestByRoomId = new HashMap<>();
        if (!roomIds.isEmpty()) {
            for (ChatMessage message : chatMessageRepository.findLatestMessagesByRoomIds(roomIds)) {
                latestByRoomId.merge(
                        message.getChatRoom().getChatRoomId(),
                        message,
                        (left, right) -> isLaterChatMessage(right, left) ? right : left
                );
            }
        }

        List<ChatRoomDto.Response> responses = myRoomMembers.stream()
                .map(rm -> {
                    ChatRoom room = rm.getChatRoom();
                    ChatMessage latestMessage = latestByRoomId.get(room.getChatRoomId());
                    return ChatRoomDto.Response.builder()
                            .chatRoomId(room.getChatRoomId())
                            .title(room.getTitle())
                            .type(room.getType())
                            .lastMessage(toLastMessagePreview(latestMessage))
                            .lastMessageTime(formatChatTime(latestMessage == null ? null : latestMessage.getCreatedAt()))
                            .unreadCount(rm.getUnreadCount())
                            .build();
                })
                .collect(Collectors.toList());

        return new ResponseEntity<>(responses, HttpStatus.OK);
    }

    private boolean isLaterChatMessage(ChatMessage candidate, ChatMessage current) {
        if (current == null) {
            return true;
        }
        if (candidate == null) {
            return false;
        }
        LocalDateTime candidateCreatedAt = candidate.getCreatedAt();
        LocalDateTime currentCreatedAt = current.getCreatedAt();
        if (candidateCreatedAt != null && currentCreatedAt != null) {
            if (!candidateCreatedAt.equals(currentCreatedAt)) {
                return candidateCreatedAt.isAfter(currentCreatedAt);
            }
        } else if (candidateCreatedAt != null) {
            return true;
        } else if (currentCreatedAt != null) {
            return false;
        }

        Long candidateMessageId = candidate.getMessageId();
        Long currentMessageId = current.getMessageId();
        return candidateMessageId != null
                && (currentMessageId == null || candidateMessageId > currentMessageId);
    }

    private ChatRoomMember findCurrentRoomMember(Long roomId, Member loginMember) {
        return chatRoomMemberRepository
                .findByChatRoomChatRoomIdAndMemberMemberId(roomId, loginMember.getMemberId())
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.ACCESS_DENIED));
    }

    private String toLastMessagePreview(ChatMessage message) {
        if (message == null) {
            return null;
        }
        if (message.getType() == ChatMessage.MessageType.FILE) {
            return "첨부파일";
        }
        return message.getMessage();
    }

    private String formatChatTime(LocalDateTime createdAt) {
        if (createdAt == null) {
            return null;
        }
        return createdAt.atZone(CHAT_ZONE_ID).toOffsetDateTime().format(CHAT_TIME_FORMATTER);
    }

    private MediaType parseMediaType(String rawContentType) {
        if (rawContentType == null || rawContentType.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            return MediaType.parseMediaType(rawContentType);
        } catch (Exception ignored) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    private void closeQuietly(S3Object s3Object) {
        if (s3Object == null) {
            return;
        }
        try {
            s3Object.close();
        } catch (Exception ignored) {
        }
    }

    private boolean isRasterImageAttachment(String contentType, String fileName) {
        return S3Service.isAllowedRasterImageContentType(contentType)
                || S3Service.isAllowedRasterImageFileName(fileName);
    }

    private String resolveRasterImageContentType(String storedContentType, String objectKey) {
        if (S3Service.isAllowedRasterImageContentType(storedContentType)) {
            return storedContentType;
        }
        return S3Service.inferRasterImageContentType(objectKey);
    }

    private String decodeObjectKey(String rawPath) {
        try {
            String decoded = URLDecoder.decode(rawPath, StandardCharsets.UTF_8);
            if (decoded.startsWith("http://") || decoded.startsWith("https://")) {
                URI uri = URI.create(decoded);
                String path = uri.getPath();
                String bucketPrefix = "/" + s3Bucket + "/";
                if (path.startsWith(bucketPrefix)) {
                    return path.substring(bucketPrefix.length());
                }
                return path.startsWith("/") ? path.substring(1) : path;
            }
            return decoded;
        } catch (Exception ignored) {
            return rawPath;
        }
    }

    private boolean isValidChatObjectKey(String objectKey) {
        return objectKey != null
                && !objectKey.isBlank()
                && objectKey.length() <= CHAT_OBJECT_KEY_MAX_LENGTH
                && objectKey.startsWith(CHAT_OBJECT_PREFIX)
                && !objectKey.contains("..")
                && !objectKey.contains("\\")
                && !objectKey.startsWith("/")
                && !objectKey.contains("?")
                && !objectKey.contains("#")
                && objectKey.chars().noneMatch(Character::isWhitespace);
    }

    private void verifyCurrentMemberCanAccessChatFile(String objectKey) {
        if (!isValidChatObjectKey(objectKey)) {
            return;
        }

        Member loginMember = memberService.loginMemberFindByToken();
        Long embeddedRoomId = extractEmbeddedChatRoomId(objectKey);
        if (embeddedRoomId != null) {
            findCurrentRoomMember(embeddedRoomId, loginMember);
            return;
        }

        Optional<ChatMessage> attachmentMessage = findAttachmentMessage(objectKey);
        if (attachmentMessage.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.ACCESS_DENIED);
        }
        findCurrentRoomMember(attachmentMessage.get().getChatRoom().getChatRoomId(), loginMember);
    }

    private Long extractEmbeddedChatRoomId(String objectKey) {
        String roomPrefix = CHAT_OBJECT_PREFIX + "rooms/";
        if (objectKey == null || !objectKey.startsWith(roomPrefix)) {
            return null;
        }
        int roomIdStart = roomPrefix.length();
        int roomIdEnd = objectKey.indexOf('/', roomIdStart);
        if (roomIdEnd <= roomIdStart) {
            return null;
        }
        try {
            long roomId = Long.parseLong(objectKey.substring(roomIdStart, roomIdEnd));
            return roomId > 0 ? roomId : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private Optional<ChatMessage> findAttachmentMessage(String objectKey) {
        String encodedObjectKey = URLEncoder.encode(objectKey, StandardCharsets.UTF_8);
        Optional<ChatMessage> encodedMatch = safeAttachmentMatches(encodedObjectKey).stream()
                .filter(message -> attachmentUrlReferencesObjectKey(message.getAttachmentUrl(), objectKey))
                .findFirst();
        if (encodedMatch.isPresent()) {
            return encodedMatch;
        }

        return safeAttachmentMatches(objectKey).stream()
                .filter(message -> attachmentUrlReferencesObjectKey(message.getAttachmentUrl(), objectKey))
                .findFirst();
    }

    private List<ChatMessage> safeAttachmentMatches(String attachmentUrlToken) {
        List<ChatMessage> matches = chatMessageRepository.findTop10ByAttachmentUrlContaining(attachmentUrlToken);
        return matches == null ? List.of() : matches;
    }

    private boolean attachmentUrlReferencesObjectKey(String attachmentUrl, String objectKey) {
        if (attachmentUrl == null || objectKey == null) {
            return false;
        }
        String encodedObjectKey = URLEncoder.encode(objectKey, StandardCharsets.UTF_8);
        String normalizedUrl = attachmentUrl.trim();
        return normalizedUrl.contains("path=" + encodedObjectKey)
                || normalizedUrl.contains("/upload-files/" + objectKey)
                || normalizedUrl.contains("/" + s3Bucket + "/" + objectKey);
    }
}
