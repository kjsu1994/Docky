package community.chat;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.S3Object;
import community.board.service.S3Service;
import community.chat.controller.ChatRoomController;
import community.chat.repository.ChatMessageRepository;
import community.chat.repository.ChatRoomMemberRepository;
import community.chat.repository.ChatRoomRepository;
import community.chat.service.AiChatRoomService;
import community.chat.service.ChatService;
import community.member.mapper.MemberMapper;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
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
        ChatRoomController controller = controller(amazonS3Client);
        S3Object s3Object = new S3Object();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType("image/svg+xml");
        s3Object.setObjectMetadata(metadata);
        when(amazonS3Client.getObject("upload-files", "chat/vector.svg")).thenReturn(s3Object);

        ResponseEntity<?> response = controller.viewChatFile("chat/vector.svg");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        verify(amazonS3Client).getObject("upload-files", "chat/vector.svg");
    }

    private ChatRoomController controller(AmazonS3Client amazonS3Client) {
        ChatRoomController controller = new ChatRoomController(
                mock(ChatRoomRepository.class),
                mock(ChatRoomMemberRepository.class),
                mock(ChatMessageRepository.class),
                mock(MemberService.class),
                mock(ChatService.class),
                mock(AiChatRoomService.class),
                mock(S3Service.class),
                mock(MemberMapper.class),
                amazonS3Client
        );
        ReflectionTestUtils.setField(controller, "s3Bucket", "upload-files");
        return controller;
    }
}
