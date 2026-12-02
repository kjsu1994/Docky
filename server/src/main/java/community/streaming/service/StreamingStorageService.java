package community.streaming.service;

import community.config.StreamingProperties;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class StreamingStorageService {

    private static final long INBOX_STABLE_SECONDS = 10L;
    private static final int MAX_INBOX_SCAN_LIMIT = 100;
    private static final List<String> SUPPORTED_EXTENSIONS = List.of("mp4", "mov", "mkv", "webm");
    private static final Pattern HLS_SEGMENT_FILE_NAME = Pattern.compile("segment_\\d{5,}\\.ts");

    private final StreamingProperties streamingProperties;

    public Path resolveRoot() {
        return Paths.get(streamingProperties.getStorage().getRoot()).normalize().toAbsolutePath();
    }

    public Path ensureRoot() {
        try {
            Path root = resolveRoot();
            Files.createDirectories(root);
            Files.createDirectories(root.resolve("inbox"));
            Files.createDirectories(root.resolve("raw"));
            Files.createDirectories(root.resolve("hls"));
            Files.createDirectories(root.resolve("thumb"));
            Files.createDirectories(root.resolve("tmp"));
            return root;
        } catch (IOException e) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "스트리밍 저장소를 준비하지 못했습니다.");
        }
    }

    public String detectExtension(MultipartFile file) {
        String originalName = file == null ? null : file.getOriginalFilename();
        return detectExtension(originalName);
    }

    public String detectExtension(String originalName) {
        if (!StringUtils.hasText(originalName) || !originalName.contains(".")) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "지원하지 않는 영상 파일 형식입니다.");
        }

        String extension = originalName.substring(originalName.lastIndexOf(".") + 1).toLowerCase();
        if (!SUPPORTED_EXTENSIONS.contains(extension)) {
            throw new BusinessLogicException(
                    ExceptionCode.INVALID_INPUT_VALUE,
                    "현재는 MP4, MOV, MKV, WEBM 파일만 업로드할 수 있습니다."
            );
        }
        return extension;
    }

    public Path resolveInboxDirectory() {
        return resolveRoot().resolve("inbox");
    }

    public List<InboxFileItem> scanInboxFiles(int limit) {
        ensureRoot();
        int safeLimit = Math.min(Math.max(0, limit), MAX_INBOX_SCAN_LIMIT);
        if (safeLimit == 0) {
            return List.of();
        }
        PriorityQueue<InboxFileCandidate> latestFiles = new PriorityQueue<>(
                Comparator.comparing(InboxFileCandidate::getModifiedAt)
        );
        try (Stream<Path> stream = Files.list(resolveInboxDirectory())) {
            stream
                    .filter(Files::isRegularFile)
                    .map(this::toInboxFileCandidate)
                    .forEach(item -> {
                        if (latestFiles.size() < safeLimit) {
                            latestFiles.offer(item);
                            return;
                        }
                        InboxFileCandidate oldestKept = latestFiles.peek();
                        if (oldestKept != null && item.getModifiedAt().isAfter(oldestKept.getModifiedAt())) {
                            latestFiles.poll();
                            latestFiles.offer(item);
                        }
                    });
            return latestFiles.stream()
                    .sorted(Comparator.comparing(InboxFileCandidate::getModifiedAt).reversed())
                    .map(candidate -> toInboxFileItem(candidate.getPath(), candidate.getModifiedAt()))
                    .collect(Collectors.toList());
        } catch (IOException e) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "inbox 파일 목록을 불러오지 못했습니다.");
        }
    }

    public InboxFileItem getInboxFileItem(String fileName) {
        ensureRoot();
        String safeFileName = requireDirectInboxFileName(fileName);
        Path inboxFilePath = resolveInboxFile(safeFileName);
        if (!Files.exists(inboxFilePath) || !Files.isRegularFile(inboxFilePath)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "선택한 inbox 파일을 찾을 수 없습니다.");
        }
        return toInboxFileItem(inboxFilePath);
    }

    public Path resolveInboxFile(String fileName) {
        Path inboxDir = resolveInboxDirectory().normalize().toAbsolutePath();
        Path resolved = inboxDir.resolve(fileName).normalize().toAbsolutePath();
        if (!resolved.startsWith(inboxDir)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "잘못된 inbox 파일 경로입니다.");
        }
        return resolved;
    }

    public Path saveSourceFile(Long videoId, String extension, MultipartFile file) {
        ensureRoot();
        Path sourceDir = resolveRoot().resolve("raw").resolve(String.valueOf(videoId));
        Path sourcePath = sourceDir.resolve("source." + extension);
        try {
            Files.createDirectories(sourceDir);
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, sourcePath, StandardCopyOption.REPLACE_EXISTING);
            }
            return sourcePath;
        } catch (IOException e) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "원본 영상을 저장하지 못했습니다.");
        }
    }

    public Path moveInboxFileToRaw(Long videoId, String extension, Path inboxFilePath) {
        ensureRoot();
        Path sourceDir = resolveRoot().resolve("raw").resolve(String.valueOf(videoId));
        Path sourcePath = sourceDir.resolve("source." + extension);
        try {
            Files.createDirectories(sourceDir);
            Files.move(inboxFilePath, sourcePath, StandardCopyOption.REPLACE_EXISTING);
            return sourcePath;
        } catch (IOException e) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "inbox 영상을 원본 폴더로 이동하지 못했습니다.");
        }
    }

    public Path saveSourceStream(Long videoId, String extension, InputStream inputStream) {
        ensureRoot();
        Path sourceDir = resolveRoot().resolve("raw").resolve(String.valueOf(videoId));
        Path sourcePath = sourceDir.resolve("source." + extension);
        try {
            Files.createDirectories(sourceDir);
            Files.copy(inputStream, sourcePath, StandardCopyOption.REPLACE_EXISTING);
            return sourcePath;
        } catch (IOException e) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "failed to save streaming source file.");
        }
    }

    public Path resolveSourcePath(String storedPath) {
        return resolveSafePath(storedPath);
    }

    public Path prepareHlsDirectory(Long videoId) {
        Path hlsDir = resolveRoot().resolve("hls").resolve(String.valueOf(videoId));
        try {
            Files.createDirectories(hlsDir);
            return hlsDir;
        } catch (IOException e) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "HLS 디렉터리를 만들지 못했습니다.");
        }
    }

    public Path prepareThumbnailPath(Long videoId) {
        Path thumbDir = resolveRoot().resolve("thumb").resolve(String.valueOf(videoId));
        try {
            Files.createDirectories(thumbDir);
            return thumbDir.resolve("thumbnail.jpg");
        } catch (IOException e) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "썸네일 디렉터리를 만들지 못했습니다.");
        }
    }

    public Path resolvePlaylistPath(Long videoId) {
        return resolveRoot().resolve("hls").resolve(String.valueOf(videoId)).resolve("index.m3u8");
    }

    public Path resolveThumbnailPath(Long videoId) {
        return resolveRoot().resolve("thumb").resolve(String.valueOf(videoId)).resolve("thumbnail.jpg");
    }

    public Path resolveHlsAssetPath(Long videoId, String fileName) {
        String safeFileName = requireHlsSegmentFileName(fileName);
        Path baseDir = resolveRoot().resolve("hls").resolve(String.valueOf(videoId)).normalize().toAbsolutePath();
        Path resolved = baseDir.resolve(safeFileName).normalize().toAbsolutePath();
        if (!resolved.startsWith(baseDir)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "잘못된 스트리밍 파일 경로입니다.");
        }
        return resolved;
    }

    public Resource toResource(Path path) {
        return new FileSystemResource(path);
    }

    public void deleteVideoFiles(Long videoId) {
        deleteRecursively(resolveRoot().resolve("raw").resolve(String.valueOf(videoId)));
        deleteRecursively(resolveRoot().resolve("hls").resolve(String.valueOf(videoId)));
        deleteRecursively(resolveRoot().resolve("thumb").resolve(String.valueOf(videoId)));
    }

    private Path resolveSafePath(String storedPath) {
        Path resolved = resolveRoot().resolve(storedPath).normalize().toAbsolutePath();
        if (!resolved.startsWith(resolveRoot())) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "잘못된 저장 경로입니다.");
        }
        return resolved;
    }

    private void deleteRecursively(Path path) {
        if (path == null || !Files.exists(path)) {
            return;
        }
        // Files.walk 스트림을 try-with-resources로 닫아 디렉터리 파일 핸들 누수를 방지한다.
        try (Stream<Path> walk = Files.walk(path)) {
            walk.sorted(Comparator.reverseOrder())
                    .forEach(target -> {
                        try {
                            Files.deleteIfExists(target);
                        } catch (IOException ignored) {
                            // Best-effort cleanup for admin delete flow. Ignore leftover temp files.
                        }
                    });
        } catch (IOException ignored) {
            // Cleanup failure should not block entity deletion.
        }
    }

    private InboxFileItem toInboxFileItem(Path path) {
        String fileName = path.getFileName().toString();
        try {
            FileTime lastModifiedTime = Files.getLastModifiedTime(path);
            LocalDateTime modifiedAt = LocalDateTime.ofInstant(Instant.ofEpochMilli(lastModifiedTime.toMillis()), ZoneId.systemDefault());
            return toInboxFileItem(path, modifiedAt);
        } catch (IOException e) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "inbox 파일 정보를 읽지 못했습니다.");
        }
    }

    private InboxFileCandidate toInboxFileCandidate(Path path) {
        try {
            FileTime lastModifiedTime = Files.getLastModifiedTime(path);
            LocalDateTime modifiedAt = LocalDateTime.ofInstant(Instant.ofEpochMilli(lastModifiedTime.toMillis()), ZoneId.systemDefault());
            return new InboxFileCandidate(path, modifiedAt);
        } catch (IOException e) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "inbox 파일 정보를 읽지 못했습니다.");
        }
    }

    private InboxFileItem toInboxFileItem(Path path, LocalDateTime modifiedAt) {
        String fileName = path.getFileName().toString();
        long fileSize;
        try {
            fileSize = Files.size(path);
        } catch (IOException e) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "inbox 파일 정보를 읽지 못했습니다.");
        }

        String sourceExtension = null;
        boolean ready = true;
        String blockedReason = null;
        try {
            sourceExtension = detectExtension(fileName);
        } catch (BusinessLogicException ex) {
            ready = false;
            blockedReason = ex.getMessage();
        }

        if (fileSize <= 0) {
            ready = false;
            blockedReason = "비어 있는 파일은 가져올 수 없습니다.";
        }

        if (ready && modifiedAt.isAfter(LocalDateTime.now().minusSeconds(INBOX_STABLE_SECONDS))) {
            ready = false;
            blockedReason = "파일 복사가 끝나지 않았을 수 있어 잠시 후 다시 스캔해주세요.";
        }

        return new InboxFileItem(
                fileName,
                deriveTitleFromFilename(fileName),
                sourceExtension,
                fileSize,
                modifiedAt,
                ready,
                blockedReason
        );
    }

    private String requireDirectInboxFileName(String fileName) {
        if (!StringUtils.hasText(fileName)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "가져올 inbox 파일명을 확인할 수 없습니다.");
        }
        String trimmed = fileName.trim();
        if (trimmed.contains("/") || trimmed.contains("\\")) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "inbox 파일명에는 경로를 포함할 수 없습니다.");
        }
        return trimmed;
    }

    private String requireHlsSegmentFileName(String fileName) {
        if (!StringUtils.hasText(fileName)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "스트리밍 파일명을 확인할 수 없습니다.");
        }
        String trimmed = fileName.trim();
        if (!trimmed.equals(fileName)
                || trimmed.contains("/")
                || trimmed.contains("\\")
                || trimmed.contains("?")
                || trimmed.contains("#")
                || trimmed.contains("..")
                || !HLS_SEGMENT_FILE_NAME.matcher(trimmed).matches()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "잘못된 스트리밍 파일 경로입니다.");
        }
        return trimmed;
    }

    private String deriveTitleFromFilename(String originalFilename) {
        if (!StringUtils.hasText(originalFilename)) {
            return "titleless-video";
        }
        String trimmed = originalFilename.trim();
        int extensionIndex = trimmed.lastIndexOf('.');
        if (extensionIndex <= 0) {
            return trimmed;
        }
        return trimmed.substring(0, extensionIndex);
    }

    @Getter
    @RequiredArgsConstructor
    private static class InboxFileCandidate {
        private final Path path;
        private final LocalDateTime modifiedAt;
    }

    @Getter
    @RequiredArgsConstructor
    public static class InboxFileItem {
        private final String fileName;
        private final String title;
        private final String sourceExtension;
        private final Long fileSize;
        private final LocalDateTime modifiedAt;
        private final boolean ready;
        private final String blockedReason;
    }
}
