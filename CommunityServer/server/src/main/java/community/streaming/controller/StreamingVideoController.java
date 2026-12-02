package community.streaming.controller;

import community.common.dto.SingleResponseDto;
import community.streaming.dto.StreamingVideoDto;
import community.streaming.service.StreamingStorageService;
import community.streaming.service.StreamingVideoService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.constraints.Positive;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/streaming/videos")
@Validated
@RequiredArgsConstructor
public class StreamingVideoController {

    private static final MediaType HLS_PLAYLIST = MediaType.parseMediaType("application/vnd.apple.mpegurl");
    private static final MediaType MPEG_TS = MediaType.parseMediaType("video/mp2t");
    private static final int STREAMING_THUMBNAIL_CACHE_SECONDS = 365 * 24 * 60 * 60;
    private static final String IMMUTABLE_PUBLIC_CACHE_CONTROL = "public, max-age=31536000, immutable";

    private final StreamingVideoService streamingVideoService;
    private final StreamingStorageService streamingStorageService;

    @GetMapping
    public ResponseEntity<SingleResponseDto<StreamingVideoDto.ListResponse>> getReadyVideos(
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "24") int size) {
        return ResponseEntity.ok(new SingleResponseDto<>(streamingVideoService.getReadyVideos(page, size)));
    }

    @GetMapping("/{video-id}")
    public ResponseEntity<SingleResponseDto<StreamingVideoDto.Response>> getVideo(
            @PathVariable("video-id") @Positive Long videoId) {
        return ResponseEntity.ok(new SingleResponseDto<>(streamingVideoService.getVideo(videoId, false)));
    }

    @GetMapping("/{video-id}/play")
    public ResponseEntity<SingleResponseDto<StreamingVideoDto.PlayResponse>> getPlayInfo(
            @PathVariable("video-id") @Positive Long videoId) {
        return ResponseEntity.ok(new SingleResponseDto<>(streamingVideoService.getPlayInfo(videoId)));
    }

    @GetMapping("/{video-id}/playlist.m3u8")
    public ResponseEntity<Resource> getPlaylist(@PathVariable("video-id") @Positive Long videoId) {
        return fileResponse(streamingVideoService.resolvePlaylistPath(videoId), HLS_PLAYLIST, 30);
    }

    @GetMapping("/{video-id}/hls/index.m3u8")
    public ResponseEntity<Resource> getPlaylistFromHlsDirectory(@PathVariable("video-id") @Positive Long videoId) {
        return fileResponse(streamingVideoService.resolvePlaylistPath(videoId), HLS_PLAYLIST, 30);
    }

    @GetMapping("/{video-id}/hls/{file-name:.+}")
    public ResponseEntity<Resource> getHlsSegment(
            @PathVariable("video-id") @Positive Long videoId,
            @PathVariable("file-name") String fileName) {
        // 완료된 .ts 세그먼트는 불변 파일이므로 장기 immutable 캐시를 적용해 재요청 부하를 줄인다.
        int cacheSeconds = fileName != null && fileName.endsWith(".ts") ? STREAMING_THUMBNAIL_CACHE_SECONDS : 30;
        return fileResponse(streamingVideoService.resolveHlsAssetPath(videoId, fileName), detectMediaType(fileName), cacheSeconds);
    }

    @GetMapping("/{video-id}/thumbnail")
    public ResponseEntity<Resource> getThumbnail(@PathVariable("video-id") @Positive Long videoId) {
        return fileResponse(streamingVideoService.resolveThumbnailPath(videoId), MediaType.IMAGE_JPEG, STREAMING_THUMBNAIL_CACHE_SECONDS);
    }

    private ResponseEntity<Resource> fileResponse(Path path, MediaType mediaType, int cacheSeconds) {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            return ResponseEntity.notFound().build();
        }
        Resource resource = streamingStorageService.toResource(path);
        if (!resource.exists()) {
            return ResponseEntity.notFound().build();
        }
        ResponseEntity.BodyBuilder responseBuilder = ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.ACCEPT_RANGES, "bytes");
        if (cacheSeconds >= STREAMING_THUMBNAIL_CACHE_SECONDS) {
            responseBuilder.header(HttpHeaders.CACHE_CONTROL, IMMUTABLE_PUBLIC_CACHE_CONTROL);
        } else {
            responseBuilder.cacheControl(CacheControl.maxAge(cacheSeconds, TimeUnit.SECONDS).cachePublic());
        }
        try {
            responseBuilder
                    .contentLength(Files.size(path))
                    .lastModified(Files.getLastModifiedTime(path, LinkOption.NOFOLLOW_LINKS).toMillis());
        } catch (Exception ignored) {
            // FileSystemResource can still stream the resource even if optional metadata lookup fails.
        }
        return responseBuilder.body(resource);
    }

    private MediaType detectMediaType(String fileName) {
        if (fileName.endsWith(".m3u8")) {
            return HLS_PLAYLIST;
        }
        if (fileName.endsWith(".ts")) {
            return MPEG_TS;
        }
        try {
            String probe = Files.probeContentType(Path.of(fileName));
            return probe == null ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(probe);
        } catch (Exception ignored) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
