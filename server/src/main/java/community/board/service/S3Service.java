package community.board.service;

import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.CannedAccessControlList;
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
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Transactional
@Service
public class S3Service {
    public static final int BOARD_ATTACHMENT_MAX_FILES = 5;
    public static final long BOARD_ATTACHMENT_MAX_SIZE = 20L * 1024 * 1024;
    private static final long CHAT_FILE_MAX_SIZE = 20L * 1024 * 1024;

    @Value("${cloud.aws.s3.bucket}")
    private String S3Bucket;

    private final AmazonS3Client amazonS3Client;
    private final UploadFileRepository uploadFileRepository;
    private final BoardRepository boardRepository;
    private final MemberService memberService;

    /* ── 게시판 다중파일 업로드 ─────────────────────────── */
    public List<UploadFile> uploadFiles(MultipartFile[] multipartFileList, Board board) throws Exception {
        List<UploadFile> existingFiles = uploadFileRepository.findByBoardBoardId(board.getBoardId());
        List<MultipartFile> uploadCandidates = boardAttachmentFiles(multipartFileList);
        if (uploadCandidates.isEmpty()) {
            return existingFiles;
        }
        validateBoardAttachmentFiles(uploadCandidates, existingFiles.size());

        String lastImagePath = null;

        for (MultipartFile multipartFile : uploadCandidates) {
            String fileName = BoardFileNames.buildBoardObjectKey(board.getBoardId(), multipartFile.getOriginalFilename());
            long size = multipartFile.getSize();

            ObjectMetadata objectMetaData = new ObjectMetadata();
            objectMetaData.setContentType(multipartFile.getContentType());
            objectMetaData.setContentLength(size);

            amazonS3Client.putObject(
                    new PutObjectRequest(S3Bucket, fileName, multipartFile.getInputStream(), objectMetaData)
                            .withCannedAcl(CannedAccessControlList.PublicRead)
            );

            String imagePath = amazonS3Client.getUrl(S3Bucket, fileName).toString();

            UploadFile uploadFile = new UploadFile();
            uploadFile.setBoard(board);
            uploadFile.setFileName(fileName);
            uploadFile.setImagePath(imagePath);
            uploadFileRepository.save(uploadFile);

            // 이미지 파일일 때만 대표이미지로 추적
            String contentType = multipartFile.getContentType();
            if (contentType != null && contentType.startsWith("image/")) {
                lastImagePath = imagePath;
            }
        }

        // 대표이미지 저장 - boardRepository로 명시적 save
        if (lastImagePath != null) {
            Board managedBoard = boardRepository.findById(board.getBoardId()).orElse(board);
            managedBoard.setDelegateImagePath(lastImagePath);
            boardRepository.save(managedBoard);
        }

        return uploadFileRepository.findByBoardBoardId(board.getBoardId());
    }

    public void validateBoardAttachmentRequest(MultipartFile[] multipartFileList, int existingFileCount) {
        validateBoardAttachmentFiles(boardAttachmentFiles(multipartFileList), existingFileCount);
    }

    public int countBoardAttachments(Long boardId) {
        if (boardId == null) {
            return 0;
        }
        return uploadFileRepository.findByBoardBoardId(boardId).size();
    }

    public void deleteBoardStorageObjects(Long boardId) {
        Board board = boardRepository.findById(boardId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
        verifyBoardEditAuthority(board);

        List<UploadFile> uploadFiles = uploadFileRepository.findByBoardBoardId(boardId);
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
        String originalName = file.getOriginalFilename();
        String ext = (originalName != null && originalName.contains("."))
                ? originalName.substring(originalName.lastIndexOf("."))
                : ".jpg";

        // editor/ 폴더로 분리해서 일반 첨부파일과 구분
        String fileName = "editor/" + UUID.randomUUID() + ext;

        ObjectMetadata objectMetaData = new ObjectMetadata();
        objectMetaData.setContentType(file.getContentType());
        objectMetaData.setContentLength(file.getSize());

        amazonS3Client.putObject(
                new PutObjectRequest(S3Bucket, fileName, file.getInputStream(), objectMetaData)
                        .withCannedAcl(CannedAccessControlList.PublicRead)
        );

        return amazonS3Client.getUrl(S3Bucket, fileName).toString();
    }

    public ChatAttachmentInfo uploadChatAttachment(MultipartFile file) throws Exception {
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

        ObjectMetadata objectMetaData = new ObjectMetadata();
        objectMetaData.setContentType(file.getContentType());
        objectMetaData.setContentLength(file.getSize());

        amazonS3Client.putObject(
                new PutObjectRequest(S3Bucket, objectKey, file.getInputStream(), objectMetaData)
                        .withCannedAcl(CannedAccessControlList.PublicRead)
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
        Member member = memberService.loginMemberFindByToken();

        if (multipartFileList == null || multipartFileList.length == 0) {
            return member;
        }

        for (MultipartFile multipartFile : multipartFileList) {
            String contentType = multipartFile.getContentType();
            if (contentType == null || !contentType.startsWith("image/")) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE);
            }

            String fileName = "profile/" + UUID.randomUUID() + resolveExtension(multipartFile.getOriginalFilename());
            long size = multipartFile.getSize();

            ObjectMetadata objectMetaData = new ObjectMetadata();
            objectMetaData.setContentType(contentType);
            objectMetaData.setContentLength(size);

            amazonS3Client.putObject(
                    new PutObjectRequest(S3Bucket, fileName, multipartFile.getInputStream(), objectMetaData)
                            .withCannedAcl(CannedAccessControlList.PublicRead)
            );

            // 프로필 이미지는 same-origin proxy URL로 저장해서 운영 도메인/프록시에서도 inline 렌더를 보장한다.
            // Store proxy URL for stable rendering across reverse proxy + mixed-content environments.
            member.setProfileUrl("/api/image/view?path=" + URLEncoder.encode(fileName, StandardCharsets.UTF_8));
        }
        return member;
    }

    private String resolveExtension(String originalName) {
        if (originalName == null || !originalName.contains(".")) {
            return ".jpg";
        }
        return originalName.substring(originalName.lastIndexOf("."));
    }

    private List<MultipartFile> boardAttachmentFiles(MultipartFile[] multipartFileList) {
        if (multipartFileList == null || multipartFileList.length == 0) {
            return List.of();
        }
        return Arrays.stream(multipartFileList)
                .filter(file -> file != null && !file.isEmpty())
                .collect(Collectors.toList());
    }

    private void validateBoardAttachmentFiles(List<MultipartFile> files, int existingFileCount) {
        int safeExistingCount = Math.max(0, existingFileCount);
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
        Board board = boardRepository.findById(boardId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.BOARD_NOT_FOUND));
        verifyBoardEditAuthority(board);

        UploadFile uploadFile = uploadFileRepository.findByFileIdAndBoardBoardId(fileId, boardId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.UPLOAD_FILE_NOT_FOUND));

        deleteObjectIfExists(uploadFile.getFileName());

        uploadFileRepository.delete(uploadFile);
        updateDelegateImagePath(board);

        return uploadFileRepository.findByBoardBoardId(boardId);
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
        List<UploadFile> files = uploadFileRepository.findByBoardBoardId(board.getBoardId());
        String imagePath = files.stream()
                .filter(file -> isImageFile(file.getFileName()))
                .max(Comparator.comparing(UploadFile::getFileId))
                .map(UploadFile::getImagePath)
                .orElse(null);

        board.setDelegateImagePath(imagePath);
        boardRepository.save(board);
    }

    private boolean isImageFile(String fileName) {
        if (fileName == null) {
            return false;
        }
        String lower = fileName.toLowerCase();
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                lower.endsWith(".png") || lower.endsWith(".gif") ||
                lower.endsWith(".webp") || lower.endsWith(".bmp");
    }

    @Getter
    @RequiredArgsConstructor
    public static class ChatAttachmentInfo {
        private final String objectKey;
        private final String originalFileName;
        private final String contentType;
        private final long size;
    }
}
