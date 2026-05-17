package community.chat.controller;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.S3Object;
import com.amazonaws.services.s3.model.S3ObjectInputStream;
import community.board.service.S3Service;
import community.chat.dto.ChatMessageDto;
import community.chat.dto.ChatRoomDto;
import community.chat.entity.ChatRoom;
import community.chat.entity.ChatRoomMember;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.chat.service.AiChatRoomService;
import community.chat.service.ChatService;
import community.common.dto.MultiResponseDto;
import community.member.dto.MemberDto;
import community.member.entity.Member;
import community.member.mapper.MemberMapper;
import community.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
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

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@RestController
@RequestMapping("/chat")
public class ChatRoomController {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatRoomMemberRepository chatRoomMemberRepository;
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
    public ResponseEntity<?> uploadChatFile(@PathVariable Long roomId,
                                            @RequestParam("file") MultipartFile file) throws Exception {
        Member loginMember = memberService.loginMemberFindByToken();
        chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(roomId, loginMember.getMemberId())
                .orElseThrow(() -> new RuntimeException("채팅방 참여 정보가 없습니다."));

        S3Service.ChatAttachmentInfo attachment = s3Service.uploadChatAttachment(file);
        String encodedPath = URLEncoder.encode(attachment.getObjectKey(), StandardCharsets.UTF_8);
        String encodedName = URLEncoder.encode(attachment.getOriginalFileName(), StandardCharsets.UTF_8);
        boolean imageFile = isImageAttachment(attachment.getContentType(), attachment.getOriginalFileName());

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
     * Inline preview endpoint for chat attachments. Image tags can access this without auth header.
     */
    @GetMapping("/file/view")
    public ResponseEntity<?> viewChatFile(@RequestParam("path") String path) {
        String objectKey = decodeObjectKey(path);

        try {
            S3Object s3Object = amazonS3Client.getObject(s3Bucket, objectKey);
            S3ObjectInputStream inputStream = s3Object.getObjectContent();
            String contentType = s3Object.getObjectMetadata().getContentType();

            return ResponseEntity.ok()
                    .contentType(parseMediaType(contentType))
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

        try {
            S3Object s3Object = amazonS3Client.getObject(s3Bucket, objectKey);
            S3ObjectInputStream inputStream = s3Object.getObjectContent();
            String contentType = s3Object.getObjectMetadata().getContentType();
            String downloadName = (name == null || name.isBlank())
                    ? objectKey.substring(objectKey.lastIndexOf('/') + 1)
                    : name;
            String encodedFileName = URLEncoder.encode(downloadName, StandardCharsets.UTF_8)
                    .replaceAll("\\+", "%20");

            return ResponseEntity.ok()
                    .contentType(parseMediaType(contentType))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename*=UTF-8''" + encodedFileName)
                    .header(HttpHeaders.CONTENT_LENGTH, String.valueOf(s3Object.getObjectMetadata().getContentLength()))
                    .body(new InputStreamResource(inputStream));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("message", "파일을 찾을 수 없습니다."));
        }
    }

    /**
     * Mark a room as read and reset unread count for the current member.
     */
    @PatchMapping("/room/{roomId}/read")
    public ResponseEntity<?> readRoom(@PathVariable Long roomId) {
        Member loginMember = memberService.loginMemberFindByToken();
        ChatRoomMember roomMember = chatRoomMemberRepository
                .findByChatRoomChatRoomIdAndMemberMemberId(roomId, loginMember.getMemberId())
                .orElseThrow(() -> new RuntimeException("채팅방 참여 정보를 찾을 수 없습니다."));

        roomMember.resetUnreadCount();
        chatRoomMemberRepository.save(roomMember);

        return new ResponseEntity<>(HttpStatus.OK);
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
    public ResponseEntity<?> createRoom(@RequestBody ChatRoomDto.Post post) {
        Member loginMember = memberService.loginMemberFindByToken();

        ChatRoom room = ChatRoom.builder()
                .title(post.getTitle())
                .type(post.getType())
                .build();
        ChatRoom savedRoom = chatRoomRepository.save(room);

        ChatRoomMember creatorMember = ChatRoomMember.builder()
                .chatRoom(savedRoom)
                .member(loginMember)
                .build();
        chatRoomMemberRepository.save(creatorMember);

        if (post.getMemberIds() != null) {
            for (Long memberId : post.getMemberIds()) {
                if (memberId == loginMember.getMemberId()) {
                    continue;
                }

                Member member = memberService.findVerifiedMember(memberId);
                ChatRoomMember roomMember = ChatRoomMember.builder()
                        .chatRoom(savedRoom)
                        .member(member)
                        .build();
                chatRoomMemberRepository.save(roomMember);
            }
        }

        chatService.enterChatRoom(savedRoom.getChatRoomId());

        return new ResponseEntity<>(savedRoom.getChatRoomId(), HttpStatus.CREATED);
    }

    /**
     * Invite additional members into a room.
     */
    @PostMapping("/room/{roomId}/invite")
    public ResponseEntity<?> inviteMember(@PathVariable Long roomId, @RequestBody List<Long> memberIds) {
        ChatRoom room = chatRoomRepository.findById(roomId)
                .orElseThrow(() -> new RuntimeException("채팅방을 찾을 수 없습니다."));

        for (Long memberId : memberIds) {
            if (chatRoomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(roomId, memberId).isPresent()) {
                continue;
            }

            Member member = memberService.findVerifiedMember(memberId);
            ChatRoomMember roomMember = ChatRoomMember.builder()
                    .chatRoom(room)
                    .member(member)
                    .build();
            chatRoomMemberRepository.save(roomMember);
        }

        return new ResponseEntity<>(HttpStatus.OK);
    }

    /**
     * Leave the room and broadcast a leave system message.
     */
    @DeleteMapping("/room/{roomId}/leave")
    public ResponseEntity<?> leaveRoom(@PathVariable Long roomId) {
        Member loginMember = memberService.loginMemberFindByToken();
        chatService.leaveChatRoom(roomId, loginMember);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }

    /**
     * Fetch current room members for chat sidebar/member list.
     */
    @GetMapping("/room/{roomId}/members")
    public ResponseEntity<?> getRoomMembers(@PathVariable Long roomId) {
        List<ChatRoomMember> roomMembers = chatRoomMemberRepository.findByChatRoomChatRoomId(roomId);

        List<MemberDto.Response> responses = roomMembers.stream()
                .map(rm -> memberMapper.memberToMemberResponse(rm.getMember(), null))
                .collect(Collectors.toList());

        return new ResponseEntity<>(responses, HttpStatus.OK);
    }

    /**
     * Fetch paged message history for a room.
     */
    @GetMapping("/room/{roomId}/messages")
    public ResponseEntity<?> getMessages(@PathVariable Long roomId,
                                         @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
                                         Pageable pageable) {
        Page<ChatMessageDto> messagePage = chatService.getMessages(roomId, pageable);
        List<ChatMessageDto> messages = messagePage.getContent();

        return new ResponseEntity<>(new MultiResponseDto<>(messages, messagePage), HttpStatus.OK);
    }

    /**
     * Fetch rooms that the current member participates in.
     */
    @GetMapping("/rooms")
    public ResponseEntity<List<ChatRoomDto.Response>> getMyRooms() {
        Member loginMember = memberService.loginMemberFindByToken();
        if (loginMember == null) {
            return new ResponseEntity<>(HttpStatus.UNAUTHORIZED);
        }

        List<ChatRoomMember> myRoomMembers = chatRoomMemberRepository.findByMemberMemberId(loginMember.getMemberId());

        List<ChatRoomDto.Response> responses = myRoomMembers.stream()
                .map(rm -> {
                    ChatRoom room = rm.getChatRoom();
                    return ChatRoomDto.Response.builder()
                            .chatRoomId(room.getChatRoomId())
                            .title(room.getTitle())
                            .type(room.getType())
                            .unreadCount(rm.getUnreadCount())
                            .build();
                })
                .collect(Collectors.toList());

        return new ResponseEntity<>(responses, HttpStatus.OK);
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
}
