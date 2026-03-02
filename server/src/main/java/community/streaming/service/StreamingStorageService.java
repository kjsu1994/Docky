package community.streaming.service;

import community.config.StreamingProperties;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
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
import java.util.Comparator;

@Service
@RequiredArgsConstructor
public class StreamingStorageService {

    private final StreamingProperties streamingProperties;

    public Path resolveRoot() {
        return Paths.get(streamingProperties.getStorage().getRoot()).normalize().toAbsolutePath();
    }

    public Path ensureRoot() {
        try {
            Path root = resolveRoot();
            Files.createDirectories(root);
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
        if (!StringUtils.hasText(originalName) || !originalName.contains(".")) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "지원하지 않는 영상 파일 형식입니다.");
        }

        String extension = originalName.substring(originalName.lastIndexOf(".") + 1).toLowerCase();
        switch (extension) {
            case "mp4":
            case "mov":
            case "mkv":
            case "webm":
                return extension;
            default:
                throw new BusinessLogicException(
                        ExceptionCode.INVALID_INPUT_VALUE,
                        "현재는 MP4, MOV, MKV, WEBM 파일만 업로드할 수 있습니다."
                );
        }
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
        Path baseDir = resolveRoot().resolve("hls").resolve(String.valueOf(videoId)).normalize().toAbsolutePath();
        Path resolved = baseDir.resolve(fileName).normalize().toAbsolutePath();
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
        try {
            Files.walk(path)
                    .sorted(Comparator.reverseOrder())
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
}
