package community.board.controller;

import community.board.service.S3Service;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/image")
@RequiredArgsConstructor
public class ImageController {

    private final S3Service s3Service;

    /**
     * 에디터 본문 이미지 업로드 전용 API
     * POST /image/upload
     *
     * 보안:
     * - SecurityConfiguration에서 hasRole("USER") 설정 필요
     * - 이미지 타입만 허용 (contentType 검증)
     * - 5MB 제한
     */
    @PostMapping("/upload")
    public ResponseEntity<?> uploadEditorImage(
            @RequestParam("file") MultipartFile file) throws Exception {

        // 1. 이미지 파일 타입 검증
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "이미지 파일만 업로드 가능합니다."));
        }

        // 2. 파일 크기 검증 (5MB)
        if (file.getSize() > 5 * 1024 * 1024) {
            return ResponseEntity.badRequest()
                    .body(Map.of("message", "이미지 크기는 5MB 이하여야 합니다."));
        }

        // 3. MinIO 업로드
        String imageUrl = s3Service.uploadEditorImage(file);

        // 4. 브라우저 접근 가능 URL로 변환 후 반환
        String publicUrl = imageUrl
                .replace("http://host.docker.internal:9000", "http://localhost:9000")
                .replace("http://minio:9000", "http://localhost:9000");

        return ResponseEntity.ok(Map.of("url", publicUrl));
    }
}