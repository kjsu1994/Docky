package community.board.service;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.PutObjectRequest;
import com.amazonaws.services.s3.model.S3Object;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ImageVariantServiceTest {

    @Test
    void resolveVariantGeneratesFallbackPngAndStoresImmutableObject() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ImageVariantService service = new ImageVariantService(amazonS3Client);
        ReflectionTestUtils.setField(service, "s3Bucket", "upload-files");
        ReflectionTestUtils.setField(service, "ffmpegBinary", "ffmpeg");
        ReflectionTestUtils.setField(service, "ffmpegTimeoutSeconds", 1L);

        String originalKey = "editor/sample.png";
        String variantKey = "image-variants/editor/sample.png/160.png";

        when(amazonS3Client.doesObjectExist("upload-files", variantKey)).thenReturn(false);
        when(amazonS3Client.getObject("upload-files", originalKey)).thenReturn(s3Object("image/png", pngBytes(), null, null));
        Date lastModified = new Date(1_700_000_000_000L);
        when(amazonS3Client.getObject("upload-files", variantKey))
                .thenReturn(s3Object("image/png", new byte[]{1, 2, 3}, "variant-etag", lastModified));

        ImageVariantService.ImageVariant variant = service.resolveVariant(originalKey, 150, "png", null);

        assertThat(variant.getContentType()).isEqualTo("image/png");
        assertThat(variant.getContentLength()).isEqualTo(3L);
        assertThat(variant.getETag()).isEqualTo("variant-etag");
        assertThat(variant.getLastModified()).isEqualTo(lastModified);
        assertThat(variant.isVaryAccept()).isFalse();

        ArgumentCaptor<PutObjectRequest> putCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(amazonS3Client).putObject(putCaptor.capture());
        PutObjectRequest putRequest = putCaptor.getValue();
        assertThat(putRequest.getBucketName()).isEqualTo("upload-files");
        assertThat(putRequest.getKey()).isEqualTo(variantKey);
        assertThat(putRequest.getMetadata().getContentType()).isEqualTo("image/png");
        assertThat(putRequest.getMetadata().getCacheControl()).isEqualTo("public, max-age=31536000, immutable");
        assertThat(putRequest.getMetadata().getContentLength()).isGreaterThan(0L);
    }

    @Test
    void resolveVariantAppliesJpegExifOrientationBeforeResizing() throws Exception {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ImageVariantService service = new ImageVariantService(amazonS3Client);
        ReflectionTestUtils.setField(service, "s3Bucket", "upload-files");

        String originalKey = "profile/rotated.jpg";
        String variantKey = "image-variants/profile/rotated.jpg/96.jpg";

        when(amazonS3Client.doesObjectExist("upload-files", variantKey)).thenReturn(false);
        when(amazonS3Client.getObject("upload-files", originalKey)).thenReturn(s3Object("image/jpeg", jpegBytesWithExifOrientation(6), null, null));
        when(amazonS3Client.getObject("upload-files", variantKey))
                .thenReturn(s3Object("image/jpeg", new byte[]{1, 2, 3}, "variant-etag", null));

        service.resolveVariant(originalKey, 96, "jpg", null);

        ArgumentCaptor<PutObjectRequest> putCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(amazonS3Client).putObject(putCaptor.capture());
        BufferedImage generated = ImageIO.read(putCaptor.getValue().getInputStream());

        assertThat(generated).isNotNull();
        assertThat(generated.getWidth()).isEqualTo(10);
        assertThat(generated.getHeight()).isEqualTo(20);
    }

    @Test
    void resolveVariantReusesExistingObjectWithoutRegeneration() {
        AmazonS3Client amazonS3Client = mock(AmazonS3Client.class);
        ImageVariantService service = new ImageVariantService(amazonS3Client);
        ReflectionTestUtils.setField(service, "s3Bucket", "upload-files");

        String variantKey = "image-variants/profile/avatar.jpg/320.jpg";
        Date lastModified = new Date(1_700_000_000_000L);
        when(amazonS3Client.doesObjectExist("upload-files", variantKey)).thenReturn(true);
        when(amazonS3Client.getObject("upload-files", variantKey))
                .thenReturn(s3Object("image/jpeg", new byte[]{4, 5, 6}, "avatar-etag", lastModified));

        ImageVariantService.ImageVariant variant = service.resolveVariant("profile/avatar.jpg", 300, "jpg", null);

        assertThat(variant.getContentType()).isEqualTo("image/jpeg");
        assertThat(variant.getContentLength()).isEqualTo(3L);
        assertThat(variant.getETag()).isEqualTo("avatar-etag");
        verify(amazonS3Client).doesObjectExist("upload-files", variantKey);
        verify(amazonS3Client).getObject("upload-files", variantKey);
    }

    private static S3Object s3Object(String contentType, byte[] bytes, String eTag, Date lastModified) {
        S3Object s3Object = new S3Object();
        ObjectMetadata metadata = new ObjectMetadata();
        metadata.setContentType(contentType);
        metadata.setContentLength(bytes.length);
        if (eTag != null) {
            metadata.setHeader("ETag", eTag);
        }
        if (lastModified != null) {
            metadata.setLastModified(lastModified);
        }
        s3Object.setObjectMetadata(metadata);
        s3Object.setObjectContent(new ByteArrayInputStream(bytes));
        return s3Object;
    }

    private static byte[] pngBytes() throws Exception {
        BufferedImage image = new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.BLUE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ImageIO.write(image, "png", outputStream);
        return outputStream.toByteArray();
    }

    private static byte[] jpegBytesWithExifOrientation(int orientation) throws Exception {
        BufferedImage image = new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.RED);
            graphics.fillRect(0, 0, 20, 10);
        } finally {
            graphics.dispose();
        }
        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", jpeg);
        byte[] original = jpeg.toByteArray();
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        result.write(original, 0, 2);
        result.write(exifOrientationSegment(orientation));
        result.write(original, 2, original.length - 2);
        return result.toByteArray();
    }

    private static byte[] exifOrientationSegment(int orientation) throws Exception {
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        payload.write(new byte[]{'E', 'x', 'i', 'f', 0, 0});
        payload.write(new byte[]{'M', 'M', 0, 42});
        writeInt(payload, 8);
        writeShort(payload, 1);
        writeShort(payload, 0x0112);
        writeShort(payload, 3);
        writeInt(payload, 1);
        writeShort(payload, orientation);
        writeShort(payload, 0);
        writeInt(payload, 0);

        ByteArrayOutputStream segment = new ByteArrayOutputStream();
        segment.write(0xFF);
        segment.write(0xE1);
        writeShort(segment, payload.size() + 2);
        segment.write(payload.toByteArray());
        return segment.toByteArray();
    }

    private static void writeShort(ByteArrayOutputStream outputStream, int value) {
        outputStream.write((value >>> 8) & 0xFF);
        outputStream.write(value & 0xFF);
    }

    private static void writeInt(ByteArrayOutputStream outputStream, int value) {
        outputStream.write((value >>> 24) & 0xFF);
        outputStream.write((value >>> 16) & 0xFF);
        outputStream.write((value >>> 8) & 0xFF);
        outputStream.write(value & 0xFF);
    }
}
