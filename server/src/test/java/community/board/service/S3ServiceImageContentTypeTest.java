package community.board.service;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.PutObjectRequest;
import community.board.repository.BoardRepository;
import community.board.repository.UploadFileRepository;
import community.exception.BusinessLogicException;
import community.member.entity.Member;
import community.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class S3ServiceImageContentTypeTest {

    @Test
    void uploadEditorImageRejectsSvgBeforeStorageUpload() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        S3Service s3Service = service(amazonS3Client, mock(MemberService.class));
        MockMultipartFile file = new MockMultipartFile("file", "vector.svg", "image/svg+xml", "<svg/>".getBytes());

        assertThatThrownBy(() -> s3Service.uploadEditorImage(file))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("이미지 파일만 업로드할 수 있습니다.");
        verify(amazonS3Client, never()).putObject(any());
    }

    @Test
    void uploadEditorImageRejectsOversizedImageBeforeStorageUpload() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        S3Service s3Service = service(amazonS3Client, mock(MemberService.class));
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "large.png",
                "image/png",
                new byte[(int) S3Service.INLINE_IMAGE_MAX_SIZE + 1]
        );

        assertThatThrownBy(() -> s3Service.uploadEditorImage(file))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("이미지 크기는 5MB 이하여야 합니다.");
        verify(amazonS3Client, never()).putObject(any());
    }

    @Test
    void uploadEditorImageRejectsMismatchedRasterSignatureBeforeStorageUpload() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        S3Service s3Service = service(amazonS3Client, mock(MemberService.class));
        MockMultipartFile file = new MockMultipartFile("file", "fake.png", "image/png", "<svg/>".getBytes());

        assertThatThrownBy(() -> s3Service.uploadEditorImage(file))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("image file content does not match its declared type.");
        verify(amazonS3Client, never()).putObject(any());
    }

    @Test
    void uploadBannerImageStoresUnderBannerPrefixAndReturnsProxyUrl() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        S3Service s3Service = service(amazonS3Client, mock(MemberService.class));
        MockMultipartFile file = png("main.png");

        String imageUrl = s3Service.uploadBannerImage(file);

        ArgumentCaptor<PutObjectRequest> requestCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(amazonS3Client).putObject(requestCaptor.capture());
        assertThat(requestCaptor.getValue().getBucketName()).isEqualTo("upload-files");
        assertThat(requestCaptor.getValue().getKey()).startsWith("banners/").endsWith(".png");
        assertThat(imageUrl).startsWith("/api/image/view?path=banners%2F").endsWith(".png");
    }

    @Test
    void uploadBannerImageRejectsSvgBeforeStorageUpload() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        S3Service s3Service = service(amazonS3Client, mock(MemberService.class));
        MockMultipartFile file = new MockMultipartFile("file", "banner.svg", "image/svg+xml", "<svg/>".getBytes());

        assertThatThrownBy(() -> s3Service.uploadBannerImage(file))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("배너 이미지는 JPG, PNG, GIF, WebP, BMP 형식만 업로드할 수 있습니다.");
        verify(amazonS3Client, never()).putObject(any());
    }

    @Test
    void userProfileRejectsSvgBeforeStorageUpload() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        MemberService memberService = mock(MemberService.class);
        when(memberService.loginMemberFindByToken()).thenReturn(new Member());
        S3Service s3Service = service(amazonS3Client, memberService);
        MockMultipartFile file = new MockMultipartFile("file", "avatar.svg", "image/svg+xml", "<svg/>".getBytes());

        assertThatThrownBy(() -> s3Service.userProfile(new MockMultipartFile[]{file}))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("프로필 이미지는 JPG, PNG, GIF, WebP, BMP 형식만 업로드할 수 있습니다.");
        verify(amazonS3Client, never()).putObject(any());
    }

    @Test
    void userProfileRejectsOversizedImageBeforeStorageUpload() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        MemberService memberService = mock(MemberService.class);
        when(memberService.loginMemberFindByToken()).thenReturn(new Member());
        S3Service s3Service = service(amazonS3Client, memberService);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "avatar.png",
                "image/png",
                new byte[(int) S3Service.INLINE_IMAGE_MAX_SIZE + 1]
        );

        assertThatThrownBy(() -> s3Service.userProfile(new MockMultipartFile[]{file}))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("프로필 이미지는 5MB 이하로 업로드할 수 있습니다.");
        verify(amazonS3Client, never()).putObject(any());
    }

    @Test
    void userProfileRejectsMultipleImagesBeforeStorageUpload() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        MemberService memberService = mock(MemberService.class);
        when(memberService.loginMemberFindByToken()).thenReturn(new Member());
        S3Service s3Service = service(amazonS3Client, memberService);

        assertThatThrownBy(() -> s3Service.userProfile(new MockMultipartFile[]{
                png("first.png"),
                png("second.png")
        }))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("profile image upload accepts one file at a time.");
        verify(amazonS3Client, never()).putObject(any());
    }

    private MockMultipartFile png(String name) {
        return new MockMultipartFile(
                "file",
                name,
                "image/png",
                new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'}
        );
    }

    private S3Service service(AmazonS3Client amazonS3Client, MemberService memberService) {
        S3Service s3Service = new S3Service(
                amazonS3Client,
                mock(UploadFileRepository.class),
                mock(BoardRepository.class),
                memberService
        );
        ReflectionTestUtils.setField(s3Service, "S3Bucket", "upload-files");
        return s3Service;
    }
}
