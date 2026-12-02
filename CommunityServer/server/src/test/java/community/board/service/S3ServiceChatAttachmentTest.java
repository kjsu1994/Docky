package community.board.service;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.PutObjectRequest;
import community.board.repository.BoardRepository;
import community.board.repository.UploadFileRepository;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class S3ServiceChatAttachmentTest {

    @Test
    void chatAttachmentStoresRoomScopedKeyAndSanitizedOriginalName() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        S3Service s3Service = service(amazonS3Client);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "../bad #name.pdf",
                "APPLICATION/PDF; charset=UTF-8",
                "pdf".getBytes()
        );

        S3Service.ChatAttachmentInfo attachment = s3Service.uploadChatAttachment(7L, file);

        assertThat(attachment.getObjectKey()).startsWith("chat/rooms/7/").endsWith(".pdf");
        assertThat(attachment.getOriginalFileName()).isEqualTo("bad__name.pdf");
        assertThat(attachment.getContentType()).isEqualTo("application/pdf");

        ArgumentCaptor<PutObjectRequest> captor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(amazonS3Client).putObject(captor.capture());
        assertThat(captor.getValue().getKey()).isEqualTo(attachment.getObjectKey());
        assertThat(captor.getValue().getMetadata().getContentType()).isEqualTo("application/pdf");
        assertThat(captor.getValue().getCannedAcl()).isNull();
    }

    @Test
    void chatAttachmentWithoutExtensionUsesBinaryObjectExtensionAndOctetStreamType() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        S3Service s3Service = service(amazonS3Client);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "attachment",
                null,
                "data".getBytes()
        );

        S3Service.ChatAttachmentInfo attachment = s3Service.uploadChatAttachment(7L, file);

        assertThat(attachment.getObjectKey()).startsWith("chat/rooms/7/").endsWith(".bin");
        assertThat(attachment.getOriginalFileName()).isEqualTo("attachment");
        assertThat(attachment.getContentType()).isEqualTo(MediaType.APPLICATION_OCTET_STREAM_VALUE);
        verify(amazonS3Client).putObject(any(PutObjectRequest.class));
    }

    private S3Service service(AmazonS3Client amazonS3Client) {
        S3Service s3Service = new S3Service(
                amazonS3Client,
                mock(UploadFileRepository.class),
                mock(BoardRepository.class),
                mock(MemberService.class)
        );
        ReflectionTestUtils.setField(s3Service, "S3Bucket", "upload-files");
        return s3Service;
    }
}
