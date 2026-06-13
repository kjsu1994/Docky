package community.board.controller;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.S3Object;
import community.board.service.ImageVariantService;
import community.board.service.S3Service;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ImageControllerTest {

    private ImageController newController(S3Service s3Service, ImageVariantService imageVariantService, AmazonS3Client amazonS3Client) {
        ImageController controller = new ImageController(s3Service, imageVariantService, amazonS3Client);
        ReflectionTestUtils.setField(controller, "s3Bucket", "upload-files");
        return controller;
    }

    @Test
    void viewEditorImageRejectsNonPublicImagePrefixBeforeS3Lookup() {
        S3Service s3Service = mock(S3Service.class);
        ImageVariantService imageVariantService = mock(ImageVariantService.class);
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ImageController controller = newController(s3Service, imageVariantService, amazonS3Client);

        ResponseEntity<?> response = controller.viewEditorImage("chat/private.png");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(amazonS3Client, never()).getObject(anyString(), anyString());
    }

    @Test
    void viewEditorImageRejectsTraversalBeforeS3Lookup() {
        S3Service s3Service = mock(S3Service.class);
        ImageVariantService imageVariantService = mock(ImageVariantService.class);
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ImageController controller = newController(s3Service, imageVariantService, amazonS3Client);

        ResponseEntity<?> response = controller.viewEditorImage("profile/../private.png");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(amazonS3Client, never()).getObject(anyString(), anyString());
    }

    @Test
    void viewEditorImageAllowsBannerImagePrefix() {
        S3Service s3Service = mock(S3Service.class);
        ImageVariantService imageVariantService = mock(ImageVariantService.class);
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ImageController controller = newController(s3Service, imageVariantService, amazonS3Client);
        S3Object s3Object = new S3Object();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType("image/png");
        metadata.setContentLength(8);
        metadata.setHeader("ETag", "banner-etag");
        Date lastModified = new Date(1_700_000_000_000L);
        metadata.setLastModified(lastModified);
        s3Object.setObjectMetadata(metadata);
        s3Object.setObjectContent(new ByteArrayInputStream(new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'}));
        when(amazonS3Client.getObject("upload-files", "banners/main.png")).thenReturn(s3Object);

        ResponseEntity<?> response = controller.viewEditorImage("banners/main.png");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("public, max-age=31536000, immutable");
        assertThat(response.getHeaders().getETag()).isEqualTo("\"banner-etag\"");
        assertThat(response.getHeaders().getLastModified()).isEqualTo(lastModified.getTime());
        assertThat(response.getHeaders().getContentLength()).isEqualTo(8L);
        assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        verify(amazonS3Client).getObject("upload-files", "banners/main.png");
    }

    @Test
    void uploadEditorImageRejectsSvgBeforeStorageUpload() throws Exception {
        S3Service s3Service = mock(S3Service.class);
        ImageVariantService imageVariantService = mock(ImageVariantService.class);
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ImageController controller = newController(s3Service, imageVariantService, amazonS3Client);
        MockMultipartFile file = new MockMultipartFile("file", "vector.svg", "image/svg+xml", "<svg/>".getBytes());

        ResponseEntity<?> response = controller.uploadEditorImage(file);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(s3Service, never()).uploadEditorImage(any());
    }

    @Test
    void viewEditorImageRejectsStoredSvgBeforeStreamingBody() {
        S3Service s3Service = mock(S3Service.class);
        ImageVariantService imageVariantService = mock(ImageVariantService.class);
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ImageController controller = newController(s3Service, imageVariantService, amazonS3Client);
        S3Object s3Object = new S3Object();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType("image/svg+xml");
        s3Object.setObjectMetadata(metadata);
        when(amazonS3Client.getObject("upload-files", "editor/vector.svg")).thenReturn(s3Object);

        ResponseEntity<?> response = controller.viewEditorImage("editor/vector.svg");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        verify(amazonS3Client).getObject("upload-files", "editor/vector.svg");
    }

    @Test
    void viewEditorImageRejectsOversizedStoredImageBeforeStreamingBody() {
        S3Service s3Service = mock(S3Service.class);
        ImageVariantService imageVariantService = mock(ImageVariantService.class);
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ImageController controller = newController(s3Service, imageVariantService, amazonS3Client);
        S3Object s3Object = new S3Object();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType("image/png");
        metadata.setContentLength(S3Service.INLINE_IMAGE_MAX_SIZE + 1);
        s3Object.setObjectMetadata(metadata);
        when(amazonS3Client.getObject("upload-files", "editor/large.png")).thenReturn(s3Object);

        ResponseEntity<?> response = controller.viewEditorImage("editor/large.png");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE);
        verify(amazonS3Client).getObject("upload-files", "editor/large.png");
    }

    @Test
    void viewImageVariantRejectsNonPublicImagePrefixBeforeVariantLookup() {
        S3Service s3Service = mock(S3Service.class);
        ImageVariantService imageVariantService = mock(ImageVariantService.class);
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ImageController controller = newController(s3Service, imageVariantService, amazonS3Client);

        ResponseEntity<?> response = controller.viewImageVariant("chat/private.png", 320, "auto", "image/webp");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verify(imageVariantService, never()).resolveVariant(anyString(), any(), anyString(), anyString());
    }

    @Test
    void viewImageVariantStreamsCachedVariantWithImmutableHeaders() {
        S3Service s3Service = mock(S3Service.class);
        ImageVariantService imageVariantService = mock(ImageVariantService.class);
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ImageController controller = newController(s3Service, imageVariantService, amazonS3Client);
        S3Object s3Object = new S3Object();
        s3Object.setObjectContent(new ByteArrayInputStream(new byte[]{1, 2, 3}));
        Date lastModified = new Date(1_700_000_000_000L);
        when(imageVariantService.resolveVariant("banners/main.png", 320, "auto", "image/avif,image/webp"))
                .thenReturn(new ImageVariantService.ImageVariant(s3Object, "image/webp", 3, "variant-etag", lastModified, true));

        ResponseEntity<?> response = controller.viewImageVariant("banners/main.png", 320, "auto", "image/avif,image/webp");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getHeaders().getCacheControl()).isEqualTo("public, max-age=31536000, immutable");
        assertThat(response.getHeaders().getContentType()).isEqualTo(org.springframework.http.MediaType.parseMediaType("image/webp"));
        assertThat(response.getHeaders().getETag()).isEqualTo("\"variant-etag\"");
        assertThat(response.getHeaders().getLastModified()).isEqualTo(lastModified.getTime());
        assertThat(response.getHeaders().getContentLength()).isEqualTo(3L);
        assertThat(response.getHeaders().getFirst("Vary")).isEqualTo("Accept");
        assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
    }
}
