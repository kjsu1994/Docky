package community.board.controller;

import community.board.service.S3Service;
import community.board.service.ImageVariantService;
import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.S3Object;
import com.amazonaws.services.s3.model.S3ObjectInputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/image")
@RequiredArgsConstructor
public class ImageController {
    private static final int OBJECT_KEY_MAX_LENGTH = 512;
    private static final List<String> PUBLIC_IMAGE_PREFIXES = List.of("editor/", "profile/", "banners/");
    private static final String PUBLIC_IMAGE_CACHE_CONTROL = "public, max-age=31536000, immutable";

    private final S3Service s3Service;
    private final ImageVariantService imageVariantService;
    private final AmazonS3Client amazonS3Client;

    @Value("${cloud.aws.s3.bucket}")
    private String s3Bucket;

    @PostMapping("/upload")
    public ResponseEntity<?> uploadEditorImage(@RequestParam("file") MultipartFile file) throws Exception {
        String contentType = file.getContentType();
        if (!S3Service.isAllowedRasterImageContentType(contentType)) {
            return ResponseEntity.badRequest().body(Map.of("message", "이미지는 JPG, PNG, GIF, WebP, BMP 형식만 업로드할 수 있습니다."));
        }

        if (file.getSize() > S3Service.INLINE_IMAGE_MAX_SIZE) {
            return ResponseEntity.badRequest().body(Map.of("message", "이미지 크기는 5MB 이하여야 합니다."));
        }

        String imageUrl = s3Service.uploadEditorImage(file);
        String objectKey = extractObjectKey(imageUrl);
        String proxyUrl = "/api/image/view?path=" + URLEncoder.encode(objectKey, StandardCharsets.UTF_8);

        return ResponseEntity.ok(Map.of("url", proxyUrl));
    }

    @GetMapping("/view")
    public ResponseEntity<InputStreamResource> viewEditorImage(@RequestParam("path") String objectKey) {
        String safeObjectKey = normalizePublicImageObjectKey(objectKey);
        if (safeObjectKey == null) {
            return ResponseEntity.badRequest().build();
        }

        try {
            S3Object s3Object = amazonS3Client.getObject(s3Bucket, safeObjectKey);
            ObjectMetadata metadata = s3Object.getObjectMetadata();
            long contentLength = metadata.getContentLength();
            if (contentLength > S3Service.INLINE_IMAGE_MAX_SIZE) {
                s3Object.close();
                return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
            }
            String contentType = resolveRasterImageContentType(metadata.getContentType(), safeObjectKey);
            if (contentType == null) {
                s3Object.close();
                return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE).build();
            }
            S3ObjectInputStream inputStream = s3Object.getObjectContent();
            ResponseEntity.BodyBuilder responseBuilder = ResponseEntity.ok()
                    .header(HttpHeaders.CACHE_CONTROL, PUBLIC_IMAGE_CACHE_CONTROL)
                    .header("X-Content-Type-Options", "nosniff")
                    .contentType(MediaType.parseMediaType(contentType));

            if (contentLength >= 0) {
                responseBuilder.contentLength(contentLength);
            }
            String eTag = normalizeETag(metadata.getETag());
            if (eTag != null) {
                responseBuilder.eTag(eTag);
            }
            if (metadata.getLastModified() != null) {
                responseBuilder.lastModified(metadata.getLastModified().getTime());
            }

            return responseBuilder.body(new InputStreamResource(inputStream));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
    }

    @GetMapping("/variant")
    public ResponseEntity<InputStreamResource> viewImageVariant(
            @RequestParam("path") String objectKey,
            @RequestParam(value = "width", required = false) Integer width,
            @RequestParam(value = "format", defaultValue = "auto") String format,
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String acceptHeader) {
        String safeObjectKey = normalizePublicImageObjectKey(objectKey);
        if (safeObjectKey == null) {
            return ResponseEntity.badRequest().build();
        }

        try {
            ImageVariantService.ImageVariant variant = imageVariantService.resolveVariant(safeObjectKey, width, format, acceptHeader);
            ResponseEntity.BodyBuilder responseBuilder = ResponseEntity.ok()
                    .header(HttpHeaders.CACHE_CONTROL, PUBLIC_IMAGE_CACHE_CONTROL)
                    .header("X-Content-Type-Options", "nosniff")
                    .contentType(MediaType.parseMediaType(variant.getContentType()));

            if (variant.isVaryAccept()) {
                responseBuilder.header(HttpHeaders.VARY, HttpHeaders.ACCEPT);
            }
            if (variant.getContentLength() >= 0) {
                responseBuilder.contentLength(variant.getContentLength());
            }
            String eTag = normalizeETag(variant.getETag());
            if (eTag != null) {
                responseBuilder.eTag(eTag);
            }
            if (variant.getLastModified() != null) {
                responseBuilder.lastModified(variant.getLastModified().getTime());
            }

            return responseBuilder.body(new InputStreamResource(variant.getS3Object().getObjectContent()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
    }

    private String normalizeETag(String eTag) {
        if (eTag == null || eTag.isBlank()) {
            return null;
        }
        return eTag.trim();
    }

    private String resolveRasterImageContentType(String storedContentType, String objectKey) {
        if (S3Service.isAllowedRasterImageContentType(storedContentType)) {
            return storedContentType;
        }
        return S3Service.inferRasterImageContentType(objectKey);
    }

    private String normalizePublicImageObjectKey(String rawObjectKey) {
        if (rawObjectKey == null || rawObjectKey.isBlank()) {
            return null;
        }
        String objectKey = extractObjectKey(rawObjectKey.trim());
        if (objectKey.isBlank()
                || objectKey.length() > OBJECT_KEY_MAX_LENGTH
                || objectKey.contains("..")
                || objectKey.contains("\\")
                || objectKey.startsWith("/")) {
            return null;
        }
        for (String prefix : PUBLIC_IMAGE_PREFIXES) {
            if (objectKey.startsWith(prefix)) {
                return objectKey;
            }
        }
        return null;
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
