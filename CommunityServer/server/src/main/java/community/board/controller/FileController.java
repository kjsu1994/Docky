package community.board.controller;

import community.board.entity.UploadFile;
import community.board.repository.UploadFileRepository;
import community.board.service.S3Service;
import community.board.support.BoardFileNames;
import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.S3Object;
import com.amazonaws.services.s3.model.S3ObjectInputStream;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.validation.constraints.Positive;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/file")
@RequiredArgsConstructor
@Validated
public class FileController {

    private final AmazonS3Client amazonS3Client;
    private final UploadFileRepository uploadFileRepository;

    @Value("${cloud.aws.s3.bucket}")
    private String s3Bucket;

    /**
     * fileId로 DB에서 fileName을 조회하고,
     * MinIO에서 직접 파일을 읽어 브라우저로 스트리밍합니다.
     * (host.docker.internal URL을 브라우저가 접근할 수 없는 문제 해결)
     */
    @GetMapping("/{file-id}")
    public ResponseEntity<InputStreamResource> downloadFile(
            @Positive @PathVariable("file-id") Long fileId) {

        // 1. DB에서 파일 정보 조회
        UploadFile uploadFile = uploadFileRepository.findByFileId(fileId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.UPLOAD_FILE_NOT_FOUND));

        if (uploadFile.getBoard() == null || uploadFile.getBoard().isHiddenYn()) {
            throw new BusinessLogicException(ExceptionCode.UPLOAD_FILE_NOT_FOUND);
        }

        String fileName = uploadFile.getFileName();
        if (!BoardFileNames.isValidBoardObjectKey(uploadFile.getBoard().getBoardId(), fileName)) {
            throw new BusinessLogicException(ExceptionCode.UPLOAD_FILE_NOT_FOUND);
        }

        try {
            // 2. MinIO(S3)에서 파일 스트림 가져오기
            S3Object s3Object = amazonS3Client.getObject(s3Bucket, fileName);
            long contentLength = s3Object.getObjectMetadata().getContentLength();
            if (contentLength > S3Service.BOARD_ATTACHMENT_MAX_SIZE) {
                closeQuietly(s3Object);
                return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
            }
            S3ObjectInputStream s3InputStream = s3Object.getObjectContent();

            // 3. Content-Type 결정 (없으면 기본값 octet-stream)
            String contentType = s3Object.getObjectMetadata().getContentType();

            // 4. 한글 파일명 인코딩 처리 (RFC 5987)
            String encodedFileName = URLEncoder.encode(BoardFileNames.toDisplayName(fileName), StandardCharsets.UTF_8)
                    .replace("+", "%20");

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename*=UTF-8''" + encodedFileName)
                    .header(HttpHeaders.CONTENT_LENGTH,
                            String.valueOf(contentLength))
                    .header("X-Content-Type-Options", "nosniff")
                    .contentType(parseMediaType(contentType))
                    .body(new InputStreamResource(s3InputStream));

        } catch (Exception e) {
            // MinIO에서 파일을 가져오지 못한 경우
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    private MediaType parseMediaType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
        try {
            return MediaType.parseMediaType(contentType);
        } catch (Exception ignored) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    private void closeQuietly(S3Object s3Object) {
        if (s3Object == null) {
            return;
        }
        try {
            s3Object.close();
        } catch (Exception ignored) {
        }
    }
}
