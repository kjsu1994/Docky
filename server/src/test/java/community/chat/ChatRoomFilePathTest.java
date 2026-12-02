package community.chat;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.S3Object;
import community.board.service.S3Service;
import community.chat.controller.ChatRoomController;
import community.chat.entity.ChatMessage;
import community.chat.entity.ChatRoom;
import community.chat.entity.ChatRoomMember;
import community.chat.repository.ChatMessageRepository;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.chat.service.AiChatRoomService;
import community.chat.service.ChatService;
import community.exception.BusinessLogicException;
import community.member.entity.Member;
import community.member.mapper.MemberMapper;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatRoomFilePathTest {

    @Test
    void viewChatFileRejectsNonChatPrefixBeforeS3Lookup() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ChatRoomController controller = controller(amazonS3Client);

        ResponseEntity<?> response = controller.viewChatFile("profile/avatar.png");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(amazonS3Client, never()).getObject(anyString(), anyString());
    }

    @Test
    void downloadChatFileRejectsTraversalBeforeS3Lookup() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ChatRoomController controller = controller(amazonS3Client);

        ResponseEntity<?> response = controller.downloadChatFile("chat/../private.png", "private.png");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(amazonS3Client, never()).getObject(anyString(), anyString());
    }

    @Test
    void viewChatFileRejectsStoredSvgBeforeStreamingBody() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ChatRoomMemberRepository roomMemberRepository = mock(ChatRoomMemberRepository.class);
        MemberService memberService = mock(MemberService.class);
        ChatRoomController controller = controller(amazonS3Client, roomMemberRepository, mock(ChatMessageRepository.class), memberService);
        grantRoomAccess(roomMemberRepository, memberService, 7L, 99L);
        S3Object s3Object = new S3Object();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType("image/svg+xml");
        s3Object.setObjectMetadata(metadata);
        when(amazonS3Client.getObject("upload-files", "chat/rooms/7/vector.svg")).thenReturn(s3Object);

        ResponseEntity<?> response = controller.viewChatFile("chat/rooms/7/vector.svg");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        verify(amazonS3Client).getObject("upload-files", "chat/rooms/7/vector.svg");
    }

    @Test
    void viewChatFileRejectsOversizedStoredAttachmentBeforeStreamingBody() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ChatRoomMemberRepository roomMemberRepository = mock(ChatRoomMemberRepository.class);
        MemberService memberService = mock(MemberService.class);
        ChatRoomController controller = controller(amazonS3Client, roomMemberRepository, mock(ChatMessageRepository.class), memberService);
        grantRoomAccess(roomMemberRepository, memberService, 7L, 99L);
        S3Object s3Object = new S3Object();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType("image/png");
        metadata.setContentLength(S3Service.CHAT_FILE_MAX_SIZE + 1);
        s3Object.setObjectMetadata(metadata);
        when(amazonS3Client.getObject("upload-files", "chat/rooms/7/large.png")).thenReturn(s3Object);

        ResponseEntity<?> response = controller.viewChatFile("chat/rooms/7/large.png");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        verify(amazonS3Client).getObject("upload-files", "chat/rooms/7/large.png");
    }

    @Test
    void downloadChatFileRejectsOversizedStoredAttachmentBeforeStreamingBody() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ChatRoomMemberRepository roomMemberRepository = mock(ChatRoomMemberRepository.class);
        MemberService memberService = mock(MemberService.class);
        ChatRoomController controller = controller(amazonS3Client, roomMemberRepository, mock(ChatMessageRepository.class), memberService);
        grantRoomAccess(roomMemberRepository, memberService, 7L, 99L);
        S3Object s3Object = new S3Object();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType("application/octet-stream");
        metadata.setContentLength(S3Service.CHAT_FILE_MAX_SIZE + 1);
        s3Object.setObjectMetadata(metadata);
        when(amazonS3Client.getObject("upload-files", "chat/rooms/7/large.bin")).thenReturn(s3Object);

        ResponseEntity<?> response = controller.downloadChatFile("chat/rooms/7/large.bin", "large.bin");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        verify(amazonS3Client).getObject("upload-files", "chat/rooms/7/large.bin");
    }

    @Test
    void downloadChatFileSanitizesOverlongRequestedFileNameHeader() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ChatRoomMemberRepository roomMemberRepository = mock(ChatRoomMemberRepository.class);
        MemberService memberService = mock(MemberService.class);
        ChatRoomController controller = controller(amazonS3Client, roomMemberRepository, mock(ChatMessageRepository.class), memberService);
        grantRoomAccess(roomMemberRepository, memberService, 7L, 99L);
        S3Object s3Object = new S3Object();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType("application/octet-stream");
        metadata.setContentLength(3L);
        s3Object.setObjectMetadata(metadata);
        s3Object.setObjectContent(new ByteArrayInputStream(new byte[]{1, 2, 3}));
        when(amazonS3Client.getObject("upload-files", "chat/rooms/7/file.bin")).thenReturn(s3Object);
        String requestedName = "../" + "a".repeat(200) + "\r\n.bin";

        ResponseEntity<?> response = controller.downloadChatFile("chat/rooms/7/file.bin", requestedName);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        String header = response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION);
        assertThat(header).startsWith("attachment; filename*=UTF-8''");
        assertThat(header).doesNotContain("..");
        assertThat(header).doesNotContain("%0D");
        assertThat(header).doesNotContain("%0A");
        assertThat(header.length()).isLessThan(180);
        verify(amazonS3Client).getObject("upload-files", "chat/rooms/7/file.bin");
    }

    @Test
    void viewChatFileRejectsLegacyOrphanAttachmentBeforeS3Lookup() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ChatMessageRepository messageRepository = mock(ChatMessageRepository.class);
        MemberService memberService = mock(MemberService.class);
        ChatRoomController controller = controller(amazonS3Client, mock(ChatRoomMemberRepository.class), messageRepository, memberService);
        Member member = new Member();
        member.setMemberId(99L);
        when(memberService.loginMemberFindByToken()).thenReturn(member);
        when(messageRepository.findTop10ByAttachmentUrlContaining("chat%2Forphan.png")).thenReturn(List.of());
        when(messageRepository.findTop10ByAttachmentUrlContaining("chat/orphan.png")).thenReturn(List.of());

        assertThatThrownBy(() -> controller.viewChatFile("chat/orphan.png"))
                .isInstanceOf(BusinessLogicException.class);
        verify(amazonS3Client, never()).getObject(anyString(), anyString());
    }

    @Test
    void viewChatFileRejectsNonRoomMemberBeforeS3Lookup() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ChatRoomMemberRepository roomMemberRepository = mock(ChatRoomMemberRepository.class);
        ChatMessageRepository messageRepository = mock(ChatMessageRepository.class);
        MemberService memberService = mock(MemberService.class);
        ChatRoomController controller = controller(amazonS3Client, roomMemberRepository, messageRepository, memberService);
        Member member = new Member();
        member.setMemberId(99L);
        ChatRoom room = ChatRoom.builder()
                .title("secure-room")
                .type(ChatRoom.ChatRoomType.GROUP)
                .build();
        ReflectionTestUtils.setField(room, "chatRoomId", 7L);
        ChatMessage message = ChatMessage.builder()
                .chatRoom(room)
                .sender(member)
                .type(ChatMessage.MessageType.FILE)
                .message("secret.png")
                .attachmentUrl("/api/chat/file/view?path=chat%2Fsecret.png")
                .build();
        when(memberService.loginMemberFindByToken()).thenReturn(member);
        when(messageRepository.findTop10ByAttachmentUrlContaining("chat%2Fsecret.png")).thenReturn(List.of(message));
        when(roomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(7L, 99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> controller.viewChatFile("chat/secret.png"))
                .isInstanceOf(BusinessLogicException.class);
        verify(amazonS3Client, never()).getObject(anyString(), anyString());
    }

    private ChatRoomController controller(AmazonS3Client amazonS3Client) {
        return controller(
                amazonS3Client,
                mock(ChatRoomMemberRepository.class),
                mock(ChatMessageRepository.class),
                mock(MemberService.class)
        );
    }

    private ChatRoomController controller(AmazonS3Client amazonS3Client,
                                          ChatRoomMemberRepository chatRoomMemberRepository,
                                          ChatMessageRepository chatMessageRepository,
                                          MemberService memberService) {
        ChatRoomController controller = new ChatRoomController(
                mock(ChatRoomRepository.class),
                chatRoomMemberRepository,
                chatMessageRepository,
                memberService,
                mock(ChatService.class),
                mock(AiChatRoomService.class),
                mock(S3Service.class),
                mock(MemberMapper.class),
                amazonS3Client
        );
        ReflectionTestUtils.setField(controller, "s3Bucket", "upload-files");
        return controller;
    }

    private void grantRoomAccess(ChatRoomMemberRepository roomMemberRepository,
                                 MemberService memberService,
                                 Long roomId,
                                 Long memberId) {
        Member member = new Member();
        member.setMemberId(memberId);
        ChatRoom room = ChatRoom.builder()
                .title("secure-room")
                .type(ChatRoom.ChatRoomType.GROUP)
                .build();
        ReflectionTestUtils.setField(room, "chatRoomId", roomId);
        when(memberService.loginMemberFindByToken()).thenReturn(member);
        when(roomMemberRepository.findByChatRoomChatRoomIdAndMemberMemberId(roomId, memberId))
                .thenReturn(Optional.of(ChatRoomMember.builder()
                        .chatRoom(room)
                        .member(member)
                        .build()));
    }
}
