package community.board.controller;

import community.board.service.S3Service;
import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.S3Object;
import com.amazonaws.services.s3.model.S3ObjectInputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/image")
@RequiredArgsConstructor
public class ImageController {

    private final S3Service s3Service;
    private final AmazonS3Client amazonS3Client;

    @Value("${cloud.aws.s3.bucket}")
    private String s3Bucket;

    @PostMapping("/upload")
    public ResponseEntity<?> uploadEditorImage(@RequestParam("file") MultipartFile file) throws Exception {
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            return ResponseEntity.badRequest().body(Map.of("message", "Only image files are allowed."));
        }

        if (file.getSize() > 5 * 1024 * 1024) {
            return ResponseEntity.badRequest().body(Map.of("message", "Image size must be 5MB or less."));
        }

        String imageUrl = s3Service.uploadEditorImage(file);
        String objectKey = extractObjectKey(imageUrl);
        String proxyUrl = "/api/image/view?path=" + URLEncoder.encode(objectKey, StandardCharsets.UTF_8);

        return ResponseEntity.ok(Map.of("url", proxyUrl));
    }

    @GetMapping("/view")
    public ResponseEntity<InputStreamResource> viewEditorImage(@RequestParam("path") String objectKey) {
        if (objectKey == null || objectKey.isBlank() || objectKey.contains("..")) {
            return ResponseEntity.badRequest().build();
        }

        try {
            S3Object s3Object = amazonS3Client.getObject(s3Bucket, objectKey);
            S3ObjectInputStream inputStream = s3Object.getObjectContent();
            String contentType = s3Object.getObjectMetadata().getContentType();
            if (contentType == null || contentType.isBlank()) {
                contentType = inferImageContentType(objectKey);
            }

            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .body(new InputStreamResource(inputStream));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
    }

    private String inferImageContentType(String objectKey) {
        if (objectKey == null) {
            return MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }
        String lower = objectKey.toLowerCase();
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG_VALUE;
        if (lower.endsWith(".gif")) return MediaType.IMAGE_GIF_VALUE;
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".bmp")) return "image/bmp";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return MediaType.IMAGE_JPEG_VALUE;
        return MediaType.APPLICATION_OCTET_STREAM_VALUE;
    }

    private String extractObjectKey(String imageUrl) {
        try {
            URI uri = URI.create(imageUrl);
            String path = uri.getPath();
            String bucketPrefix = "/" + s3Bucket + "/";
            if (path.startsWith(bucketPrefix)) {
                return path.substring(bucketPrefix.length());
            }
            return path.startsWith("/") ? path.substring(1) : path;
        } catch (Exception e) {
            return imageUrl;
        }
    }
}
