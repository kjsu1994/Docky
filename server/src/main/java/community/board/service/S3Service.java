package community.board.service;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.PutObjectRequest;
import community.board.entity.Board;
import community.board.entity.UploadFile;
import community.board.repository.BoardRepository;
import community.board.repository.UploadFileRepository;
import community.board.support.BoardFileNames;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.MemberService;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
public class S3Service {
    public static final int BOARD_ATTACHMENT_MAX_FILES = 5;
    public static final long BOARD_ATTACHMENT_MAX_SIZE = 20L * 1024 * 1024;
    public static final long INLINE_IMAGE_MAX_SIZE = 5L * 1024 * 1024;
    public static final long CHAT_FILE_MAX_SIZE = 20L * 1024 * 1024;
    private static final int CHAT_ORIGINAL_NAME_MAX_LENGTH = 120;
    private static final int CHAT_EXTENSION_MAX_LENGTH = 20;
    private static final List<String> RASTER_IMAGE_CONTENT_TYPES = List.of(
            MediaType.IMAGE_JPEG_VALUE,
            MediaType.IMAGE_PNG_VALUE,
            MediaType.IMAGE_GIF_VALUE,
            "image/webp",
            "image/bmp"
    );
    private static final List<String> RASTER_IMAGE_EXTENSIONS = List.of(
            ".jpg",
            ".jpeg",
            ".png",
            ".gif",
            ".webp",
            ".bmp"
    );

    @Value("${cloud.aws.s3.bucket}")
    private String S3Bucket;

    private final AmazonS3Client amazonS3Client;
    private final UploadFileRepository uploadFileRepository;
    private final BoardRepository boardRepository;
    private final MemberService memberService;

    @Autowired(required = false)
    private TransactionOperations transactionOperations;

    /* ── 게시판 다중파일 업로드 ─────────────────────────── */
    public List<UploadFile> uploadFiles(MultipartFile[] multipartFileList, Board board) throws Exception {
        List<MultipartFile> uploadCandidates = boardAttachmentFiles(multipartFileList);
        if (uploadCandidates.isEmpty()) {
            return findBoardUploadFiles(board.getBoardId());
        }
        validateBoardAttachmentFiles(uploadCandidates, uploadFileRepository.countByBoardBoardId(board.getBoardId()));

        // MinIO 업로드는 DB 트랜잭션 바깥에서 수행해 대용량 파일 전송 중 커넥션 점유를 막는다.
        List<UploadedBoardObject> uploadedObjects = new ArrayList<>(uploadCandidates.size());
        String lastImagePath = null;
        try {
            for (MultipartFile multipartFile : uploadCandidates) {
                String fileName = BoardFileNames.buildBoardObjectKey(board.getBoardId(), multipartFile.getOriginalFilename());
                long size = multipartFile.getSize();

                ObjectMetadata objectMetaData = new ObjectMetadata();
                objectMetaData.setContentType(normalizeStoredContentType(multipartFile.getContentType()));
                objectMetaData.setContentLength(size);

                amazonS3Client.putObject(
                        new PutObjectRequest(S3Bucket, fileName, multipartFile.getInputStream(), objectMetaData)
                );

                String imagePath = amazonS3Client.getUrl(S3Bucket, fileName).toString();
                uploadedObjects.add(new UploadedBoardObject(fileName, imagePath));

                // 이미지 파일일 때만 대표이미지로 추적
                String contentType = normalizeContentType(multipartFile.getContentType());
                if (isAllowedRasterImageContentType(contentType)) {
                    lastImagePath = imagePath;
                }
            }

            final String resolvedLastImagePath = lastImagePath;
            return txOps().execute(status -> {
                for (UploadedBoardObject uploaded : uploadedObjects) {
                    UploadFile uploadFile = new UploadFile();
                    uploadFile.setBoard(board);
                    uploadFile.setFileName(uploaded.fileName);
                    uploadFile.setImagePath(uploaded.imagePath);
                    uploadFileRepository.save(uploadFile);
                }

                // 대표이미지 저장 - boardRepository로 명시적 save
                if (resolvedLastImagePath != null) {
                    Board managedBoard = boardRepository.findById(board.getBoardId()).orElse(board);
                    managedBoard.setDelegateImagePath(resolvedLastImagePath);
                    boardRepository.save(managedBoard);
                }

                return findBoardUploadFiles(board.getBoardId());
            });
        } catch (Exception ex) {
            for (UploadedBoardObject uploaded : uploadedObjects) {
                try {
                    deleteObjectIfExists(uploaded.fileName);
                } catch (Exception ignored) {
                    // 보상 삭제 실패가 원래 예외를 덮지 않도록 무시한다.
                }
            }
            throw ex;
        }
    }

    public void validateBoardAttachmentRequest(MultipartFile[] multipartFileList, int existingFileCount) {
        validateBoardAttachmentFiles(boardAttachmentFiles(multipartFileList), existingFileCount);
    }

    public int countBoardAttachments(Long boardId) {
        if (boardId == null) {
            return 0;
        }
        return (int) Math.min(Integer.MAX_VALUE, uploadFileRepository.countByBoardBoardId(boardId));
    }

    public List<UploadFile> findBoardAttachments(Long boardId) {
        if (boardId == null) {
            return List.of();
        }
        return findBoardUploadFiles(boardId);
    }

    public void deleteBoardStorageObjects(Long boardId) {
        Board board = boardRepository.findById(boardId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
        verifyBoardEditAuthority(board);

        List<UploadFile> uploadFiles = findBoardUploadFiles(boardId);
        for (UploadFile uploadFile : uploadFiles) {
            deleteObjectIfExists(uploadFile.getFileName());
        }
    }

    /* ── 에디터 본문 이미지 단독 업로드 ────────────────── */
    /**
     * Quill 에디터 이미지 붙여넣기/드래그앤드롭 시 호출
     * - UUID prefix로 파일명 중복 방지 및 원본 파일명 노출 차단
     * - 게시글과 무관하게 MinIO에만 저장 (DB엔 URL만 남음)
     * - 반환된 URL이 에디터 HTML의 <img src="..."> 로 삽입됨
     */
    public String uploadEditorImage(MultipartFile file) throws Exception {
        String contentType = normalizeContentType(file == null ? null : file.getContentType());
        validateRasterImageContentType(file == null ? null : file.getContentType(), "이미지 파일만 업로드할 수 있습니다.");
        validateImageSize(file, "이미지 크기는 5MB 이하여야 합니다.");
        validateRasterImageSignature(file, contentType);
        String originalName = file.getOriginalFilename();
        String ext = resolveRasterImageExtension(contentType, originalName);

        // editor/ 폴더로 분리해서 일반 첨부파일과 구분
        String fileName = "editor/" + UUID.randomUUID() + ext;

        ObjectMetadata objectMetaData = new ObjectMetadata();
        objectMetaData.setContentType(contentType);
        objectMetaData.setContentLength(file.getSize());

        amazonS3Client.putObject(
                new PutObjectRequest(S3Bucket, fileName, file.getInputStream(), objectMetaData)
        );

        return amazonS3Client.getUrl(S3Bucket, fileName).toString();
    }

    public String uploadBannerImage(MultipartFile file) throws Exception {
        String contentType = normalizeContentType(file == null ? null : file.getContentType());
        validateRasterImageContentType(contentType, "배너 이미지는 JPG, PNG, GIF, WebP, BMP 형식만 업로드할 수 있습니다.");
        validateImageSize(file, "배너 이미지는 5MB 이하로 업로드할 수 있습니다.");
        validateRasterImageSignature(file, contentType);

        String objectKey = "banners/" + UUID.randomUUID() + resolveRasterImageExtension(contentType, file.getOriginalFilename());

        ObjectMetadata objectMetaData = new ObjectMetadata();
        objectMetaData.setContentType(contentType);
        objectMetaData.setContentLength(file.getSize());

        amazonS3Client.putObject(
                new PutObjectRequest(S3Bucket, objectKey, file.getInputStream(), objectMetaData)
        );

        return "/api/image/view?path=" + URLEncoder.encode(objectKey, StandardCharsets.UTF_8);
    }

    public ChatAttachmentInfo uploadChatAttachment(Long roomId, MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "empty file cannot be uploaded.");
        }
        if (file.getSize() > CHAT_FILE_MAX_SIZE) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "chat attachment must be 20MB or smaller.");
        }

        String safeOriginalName = sanitizeChatOriginalName(file.getOriginalFilename());
        String ext = resolveSafeGenericExtension(safeOriginalName);
        String objectKey = chatObjectPrefix(roomId) + UUID.randomUUID() + ext;
        String contentType = normalizeStoredContentType(file.getContentType());

        ObjectMetadata objectMetaData = new ObjectMetadata();
        objectMetaData.setContentType(contentType);
        objectMetaData.setContentLength(file.getSize());

        amazonS3Client.putObject(
                new PutObjectRequest(S3Bucket, objectKey, file.getInputStream(), objectMetaData)
        );

        return new ChatAttachmentInfo(
                objectKey,
                safeOriginalName,
                contentType,
                file.getSize()
        );
    }

    public ChatAttachmentInfo uploadChatAttachment(MultipartFile file) throws Exception {
        return uploadChatAttachment(null, file);
    }

    @SuppressWarnings("unused")
    private ChatAttachmentInfo uploadLegacyChatAttachment(MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "빈 파일은 업로드할 수 없습니다.");
        }
        if (file.getSize() > CHAT_FILE_MAX_SIZE) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "채팅 첨부파일은 20MB 이하만 업로드할 수 있습니다.");
        }

        String originalName = file.getOriginalFilename();
        String safeOriginalName = (originalName == null || originalName.isBlank()) ? "attachment" : originalName;
        String ext = resolveExtension(safeOriginalName);
        String objectKey = "chat/" + UUID.randomUUID() + ext;
        String contentType = normalizeStoredContentType(file.getContentType());

        ObjectMetadata objectMetaData = new ObjectMetadata();
        objectMetaData.setContentType(contentType);
        objectMetaData.setContentLength(file.getSize());

        amazonS3Client.putObject(
                new PutObjectRequest(S3Bucket, objectKey, file.getInputStream(), objectMetaData)
        );

        return new ChatAttachmentInfo(
                objectKey,
                safeOriginalName,
                file.getContentType(),
                file.getSize()
        );
    }

    /* ── 유저 프로필 업로드 ─────────────────────────────── */
    public Member userProfile(MultipartFile[] multipartFileList) throws Exception {
        Member initialMember = memberService.loginMemberFindByToken();
        List<MultipartFile> uploadCandidates = nonEmptyFiles(multipartFileList);
        if (uploadCandidates.isEmpty()) {
            return initialMember;
        }
        if (uploadCandidates.size() > 1) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "profile image upload accepts one file at a time.");
        }

        MultipartFile multipartFile = uploadCandidates.get(0);
        String contentType = normalizeContentType(multipartFile.getContentType());
        validateRasterImageContentType(contentType, "프로필 이미지는 JPG, PNG, GIF, WebP, BMP 형식만 업로드할 수 있습니다.");
        validateImageSize(multipartFile, "프로필 이미지는 5MB 이하로 업로드할 수 있습니다.");

        validateRasterImageSignature(multipartFile, contentType);
        String fileName = "profile/" + UUID.randomUUID() + resolveRasterImageExtension(contentType, multipartFile.getOriginalFilename());
        long size = multipartFile.getSize();

        ObjectMetadata objectMetaData = new ObjectMetadata();
        objectMetaData.setContentType(contentType);
        objectMetaData.setContentLength(size);

        // MinIO 업로드는 DB 트랜잭션 바깥에서 수행한 뒤, 프로필 URL만 짧은 트랜잭션으로 반영한다.
        amazonS3Client.putObject(
                new PutObjectRequest(S3Bucket, fileName, multipartFile.getInputStream(), objectMetaData)
        );

        // 프로필 이미지는 same-origin proxy URL로 저장해서 운영 도메인/프록시에서도 inline 렌더를 보장한다.
        // Store proxy URL for stable rendering across reverse proxy + mixed-content environments.
        String profileUrl = "/api/image/view?path=" + URLEncoder.encode(fileName, StandardCharsets.UTF_8);
        return txOps().execute(status -> {
            Member managedMember = memberService.loginMemberFindByToken();
            managedMember.setProfileUrl(profileUrl);
            return managedMember;
        });
    }

    private String resolveExtension(String originalName) {
        if (originalName == null || !originalName.contains(".")) {
            return ".jpg";
        }
        return originalName.substring(originalName.lastIndexOf("."));
    }

    public static boolean isAllowedRasterImageContentType(String contentType) {
        String normalized = normalizeContentType(contentType);
        return normalized != null && RASTER_IMAGE_CONTENT_TYPES.contains(normalized);
    }

    public static boolean isAllowedRasterImageFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return false;
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
        return RASTER_IMAGE_EXTENSIONS.stream().anyMatch(lower::endsWith);
    }

    public static String inferRasterImageContentType(String fileName) {
        if (fileName == null) {
            return null;
        }
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return MediaType.IMAGE_PNG_VALUE;
        if (lower.endsWith(".gif")) return MediaType.IMAGE_GIF_VALUE;
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".bmp")) return "image/bmp";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return MediaType.IMAGE_JPEG_VALUE;
        return null;
    }

    private void validateRasterImageContentType(String contentType, String message) {
        if (!isAllowedRasterImageContentType(contentType)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, message);
        }
    }

    private void validateImageSize(MultipartFile file, String message) {
        if (file == null || file.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "빈 이미지는 업로드할 수 없습니다.");
        }
        if (file.getSize() > INLINE_IMAGE_MAX_SIZE) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, message);
        }
    }

    private void validateRasterImageSignature(MultipartFile file, String contentType) throws IOException {
        byte[] header = firstBytes(file, 12);
        boolean valid;
        if (MediaType.IMAGE_JPEG_VALUE.equals(contentType)) {
            valid = startsWith(header, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
        } else if (MediaType.IMAGE_PNG_VALUE.equals(contentType)) {
            valid = startsWith(header, new byte[]{(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});
        } else if (MediaType.IMAGE_GIF_VALUE.equals(contentType)) {
            valid = startsWith(header, "GIF87a".getBytes(StandardCharsets.US_ASCII))
                    || startsWith(header, "GIF89a".getBytes(StandardCharsets.US_ASCII));
        } else if ("image/webp".equals(contentType)) {
            valid = startsWith(header, "RIFF".getBytes(StandardCharsets.US_ASCII))
                    && header.length >= 12
                    && header[8] == 'W'
                    && header[9] == 'E'
                    && header[10] == 'B'
                    && header[11] == 'P';
        } else if ("image/bmp".equals(contentType)) {
            valid = startsWith(header, new byte[]{'B', 'M'});
        } else {
            valid = false;
        }
        if (!valid) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "image file content does not match its declared type.");
        }
    }

    private byte[] firstBytes(MultipartFile file, int limit) throws IOException {
        try (InputStream inputStream = file.getInputStream()) {
            return inputStream.readNBytes(limit);
        }
    }

    private boolean startsWith(byte[] value, byte[] prefix) {
        if (value.length < prefix.length) {
            return false;
        }
        for (int index = 0; index < prefix.length; index++) {
            if (value[index] != prefix[index]) {
                return false;
            }
        }
        return true;
    }

    private String resolveRasterImageExtension(String contentType, String originalName) {
        String originalExtension = resolveExtension(originalName).toLowerCase(Locale.ROOT);
        if (RASTER_IMAGE_EXTENSIONS.contains(originalExtension)) {
            return originalExtension;
        }
        String normalized = normalizeContentType(contentType);
        if (MediaType.IMAGE_PNG_VALUE.equals(normalized)) return ".png";
        if (MediaType.IMAGE_GIF_VALUE.equals(normalized)) return ".gif";
        if ("image/webp".equals(normalized)) return ".webp";
        if ("image/bmp".equals(normalized)) return ".bmp";
        return ".jpg";
    }

    private static String normalizeContentType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return null;
        }
        return contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeStoredContentType(String contentType) {
        String normalized = normalizeContentType(contentType);
        if (normalized == null) {
            return MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }
        try {
            MediaType.parseMediaType(normalized);
            return normalized;
        } catch (Exception ignored) {
            return MediaType.APPLICATION_OCTET_STREAM_VALUE;
        }
    }

    private String sanitizeChatOriginalName(String originalName) {
        if (originalName == null || originalName.isBlank()) {
            return "attachment";
        }
        String normalized = originalName.replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String baseName = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        String safeName = baseName
                .replaceAll("\\p{Cntrl}+", "_")
                .replaceAll("[\\\\/:*?\"<>|#%&+]", "_")
                .replaceAll("\\s+", "_")
                .trim();
        if (safeName.isBlank() || ".".equals(safeName) || "..".equals(safeName)) {
            return "attachment";
        }
        return truncateChatOriginalName(safeName);
    }

    private String truncateChatOriginalName(String fileName) {
        if (fileName.length() <= CHAT_ORIGINAL_NAME_MAX_LENGTH) {
            return fileName;
        }
        int dotIndex = fileName.lastIndexOf('.');
        int extensionLength = fileName.length() - dotIndex;
        if (dotIndex > 0 && extensionLength > 0 && extensionLength <= CHAT_EXTENSION_MAX_LENGTH) {
            int baseLength = CHAT_ORIGINAL_NAME_MAX_LENGTH - extensionLength;
            return fileName.substring(0, Math.max(1, baseLength)) + fileName.substring(dotIndex);
        }
        return fileName.substring(0, CHAT_ORIGINAL_NAME_MAX_LENGTH);
    }

    private String resolveSafeGenericExtension(String safeOriginalName) {
        int dotIndex = safeOriginalName == null ? -1 : safeOriginalName.lastIndexOf('.');
        if (dotIndex <= 0 || dotIndex >= safeOriginalName.length() - 1) {
            return ".bin";
        }
        String extension = safeOriginalName.substring(dotIndex).toLowerCase(Locale.ROOT);
        if (extension.length() > CHAT_EXTENSION_MAX_LENGTH
                || extension.contains("/")
                || extension.contains("\\")
                || extension.contains("?")
                || extension.contains("#")
                || extension.chars().anyMatch(Character::isWhitespace)) {
            return ".bin";
        }
        return extension;
    }

    private String chatObjectPrefix(Long roomId) {
        if (roomId == null) {
            return "chat/";
        }
        if (roomId <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
        }
        return "chat/rooms/" + roomId + "/";
    }

    private List<MultipartFile> boardAttachmentFiles(MultipartFile[] multipartFileList) {
        return nonEmptyFiles(multipartFileList);
    }

    private List<MultipartFile> nonEmptyFiles(MultipartFile[] multipartFileList) {
        if (multipartFileList == null || multipartFileList.length == 0) {
            return List.of();
        }
        return Arrays.stream(multipartFileList)
                .filter(file -> file != null && !file.isEmpty())
                .collect(Collectors.toList());
    }

    private void validateBoardAttachmentFiles(List<MultipartFile> files, long existingFileCount) {
        long safeExistingCount = Math.max(0L, existingFileCount);
        if (safeExistingCount + files.size() > BOARD_ATTACHMENT_MAX_FILES) {
            throw new BusinessLogicException(
                    ExceptionCode.INVALID_INPUT_VALUE,
                    "게시글 첨부파일은 최대 " + BOARD_ATTACHMENT_MAX_FILES + "개까지 업로드할 수 있습니다."
            );
        }

        for (MultipartFile file : files) {
            if (file.getSize() > BOARD_ATTACHMENT_MAX_SIZE) {
                throw new BusinessLogicException(
                        ExceptionCode.INVALID_INPUT_VALUE,
                        "게시글 첨부파일은 파일당 20MB 이하만 업로드할 수 있습니다."
                );
            }
        }
    }

    public List<UploadFile> deleteBoardFile(Long boardId, Long fileId) {
        String targetFileName = txOps().execute(status -> {
            Board board = boardRepository.findById(boardId)
                    .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
            verifyBoardEditAuthority(board);

            UploadFile uploadFile = uploadFileRepository.findByFileIdAndBoardBoardId(fileId, boardId)
                    .orElseThrow(() -> new BusinessLogicException(ExceptionCode.UPLOAD_FILE_NOT_FOUND));
            return uploadFile.getFileName();
        });

        deleteObjectIfExists(targetFileName);

        return txOps().execute(status -> {
            Board board = boardRepository.findById(boardId)
                    .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
            UploadFile uploadFile = uploadFileRepository.findByFileIdAndBoardBoardId(fileId, boardId)
                    .orElseThrow(() -> new BusinessLogicException(ExceptionCode.UPLOAD_FILE_NOT_FOUND));
            uploadFileRepository.delete(uploadFile);
            updateDelegateImagePath(board);
            return findBoardUploadFiles(boardId);
        });
    }

    private TransactionOperations txOps() {
        return transactionOperations != null ? transactionOperations : TransactionOperations.withoutTransaction();
    }

    private void deleteObjectIfExists(String fileName) {
        if (amazonS3Client.doesObjectExist(S3Bucket, fileName)) {
            amazonS3Client.deleteObject(S3Bucket, fileName);
        }
    }

    private void verifyBoardEditAuthority(Board board) {
        Member loginMember = memberService.loginMemberFindByToken();
        boolean isOwner = board.getMember() != null &&
                board.getMember().getMemberId() == loginMember.getMemberId();
        boolean isAdmin = loginMember.getRoles() != null &&
                loginMember.getRoles().stream()
                        .anyMatch(role ->
                                "ROLE_ADMIN".equals(role) || "ADMIN".equals(role) ||
                                        "ROLE_MASTER".equals(role) || "MASTER".equals(role));

        if (!isOwner && !isAdmin) {
            throw new BusinessLogicException(ExceptionCode.BOARD_CANNOT_CHANGE);
        }
    }

    private void updateDelegateImagePath(Board board) {
        List<UploadFile> files = findBoardUploadFiles(board.getBoardId());
        String imagePath = files.stream()
                .filter(file -> isImageFile(file.getFileName()))
                .max(Comparator.comparing(UploadFile::getFileId))
                .map(UploadFile::getImagePath)
                .orElse(null);

        board.setDelegateImagePath(imagePath);
        boardRepository.save(board);
    }

    private boolean isImageFile(String fileName) {
        return isAllowedRasterImageFileName(fileName);
    }

    private List<UploadFile> findBoardUploadFiles(Long boardId) {
        return uploadFileRepository.findByBoardBoardIdOrderByFileIdAsc(boardId);
    }

    @Getter
    @RequiredArgsConstructor
    public static class ChatAttachmentInfo {
        private final String objectKey;
        private final String originalFileName;
        private final String contentType;
        private final long size;
    }

    private static class UploadedBoardObject {
        private final String fileName;
        private final String imagePath;

        private UploadedBoardObject(String fileName, String imagePath) {
            this.fileName = fileName;
            this.imagePath = imagePath;
        }
    }
}
