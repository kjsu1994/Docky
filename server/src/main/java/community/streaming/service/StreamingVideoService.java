package community.streaming.service;

import community.config.StreamingProperties;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.streaming.dto.StreamingVideoDto;
import community.streaming.entity.StreamingVideo;
import community.streaming.repository.StreamingVideoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class StreamingVideoService {

    private static final String READY_VIDEOS_CACHE_KEY = "ready-videos";
    private static final long READY_VIDEOS_CACHE_TTL_MILLIS = 5_000L;
    private static final int READY_VIDEOS_CACHE_MAX_KEYS = 64;
    private static final int DEFAULT_READY_VIDEO_PAGE_SIZE = 24;
    private static final int MAX_READY_VIDEO_PAGE_SIZE = 50;
    private static final int DEFAULT_ADMIN_VIDEO_PAGE_SIZE = 50;
    private static final int MAX_ADMIN_VIDEO_PAGE_SIZE = 100;
    private static final int MAX_BATCH_VIDEO_FILES = 8;
    private static final int MAX_INBOX_LIST_FILES = 100;
    private static final int MAX_VIDEO_TITLE_LENGTH = 200;
    private static final int MAX_VIDEO_DESCRIPTION_LENGTH = 1000;

    private final StreamingVideoRepository streamingVideoRepository;
    private final MemberService memberService;
    private final StreamingStorageService streamingStorageService;
    private final StreamingProcessingService streamingProcessingService;
    private final StreamingProperties streamingProperties;
    private final Object readyVideosCacheLock = new Object();
    private final Map<String, CachedValue<StreamingVideoDto.ListResponse>> readyVideosCache = new ConcurrentHashMap<>();
    private final AtomicLong readyVideosCacheSequence = new AtomicLong();

    public StreamingVideoDto.Response createVideo(String title, String description, MultipartFile file) {
        if (!StringUtils.hasText(title)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "영상 제목은 필수입니다.");
        }
        Member loginMember = memberService.loginMemberFindByToken();
        return createVideoInternal(title.trim(), description, file, loginMember);
    }

    public StreamingVideoDto.ListResponse createVideos(String title, String description, List<MultipartFile> files) {
        if (files == null || files.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "업로드할 영상 파일을 하나 이상 선택해주세요.");
        }
        if (files.size() > MAX_BATCH_VIDEO_FILES) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "한 번에 최대 8개 영상만 등록할 수 있습니다.");
        }

        Member loginMember = memberService.loginMemberFindByToken();
        boolean singleFile = files.size() == 1;
        List<StreamingVideoDto.Response> items = new ArrayList<>();

        for (MultipartFile file : files) {
            String resolvedTitle = singleFile && StringUtils.hasText(title)
                    ? title.trim()
                    : deriveTitleFromFilename(file == null ? null : file.getOriginalFilename());
            items.add(createVideoInternal(resolvedTitle, description, file, loginMember));
        }
        return new StreamingVideoDto.ListResponse(items);
    }

    @Transactional(readOnly = true)
    public StreamingVideoDto.ListResponse getAdminVideos() {
        return getAdminVideos(1, DEFAULT_ADMIN_VIDEO_PAGE_SIZE);
    }

    @Transactional(readOnly = true)
    public StreamingVideoDto.ListResponse getAdminVideos(int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), MAX_ADMIN_VIDEO_PAGE_SIZE);
        Page<StreamingVideo> result = streamingVideoRepository.findAllByOrderByCreatedAtDescVideoIdDesc(
                PageRequest.of(safePage - 1, safeSize)
        );
        List<StreamingVideoDto.Response> items = result.getContent().stream()
                .map(video -> StreamingVideoDto.fromEntity(video, true))
                .collect(Collectors.toList());
        return new StreamingVideoDto.ListResponse(
                items,
                safePage,
                safeSize,
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    @Transactional(readOnly = true)
    public StreamingVideoDto.InboxListResponse getInboxFiles() {
        List<StreamingVideoDto.InboxItemResponse> items = streamingStorageService.scanInboxFiles(MAX_INBOX_LIST_FILES).stream()
                .map(StreamingVideoDto::fromInboxFile)
                .collect(Collectors.toList());
        return new StreamingVideoDto.InboxListResponse(items);
    }

    @Transactional(readOnly = true)
    public StreamingVideoDto.ListResponse getReadyVideos() {
        return getReadyVideos(1, DEFAULT_READY_VIDEO_PAGE_SIZE);
    }

    @Transactional(readOnly = true)
    public StreamingVideoDto.ListResponse getReadyVideos(int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), MAX_READY_VIDEO_PAGE_SIZE);
        String cacheKey = READY_VIDEOS_CACHE_KEY + ":" + safePage + ":" + safeSize;
        long now = System.currentTimeMillis();
        CachedValue<StreamingVideoDto.ListResponse> cached = readyVideosCache.get(cacheKey);
        if (isFresh(cached, now)) {
            return cached.value;
        }

        synchronized (readyVideosCacheLock) {
            cached = readyVideosCache.get(cacheKey);
            if (isFresh(cached, now)) {
                return cached.value;
            }
            pruneExpiredReadyVideosCache(now);

            Page<StreamingVideo> result = streamingVideoRepository.findByStatusOrderByCreatedAtDescVideoIdDesc(
                    StreamingVideo.Status.READY,
                    PageRequest.of(safePage - 1, safeSize)
            );
            List<StreamingVideoDto.Response> items = result.getContent().stream()
                    .map(video -> StreamingVideoDto.fromEntity(video, false))
                    .collect(Collectors.toList());
            StreamingVideoDto.ListResponse response = new StreamingVideoDto.ListResponse(
                    items,
                    safePage,
                    safeSize,
                    result.getTotalElements(),
                    result.getTotalPages()
            );
            if (readyVideosCache.size() >= READY_VIDEOS_CACHE_MAX_KEYS && !readyVideosCache.containsKey(cacheKey)) {
                evictOldestReadyVideoCacheEntry();
            }
            readyVideosCache.put(cacheKey, new CachedValue<>(
                    response,
                    now + READY_VIDEOS_CACHE_TTL_MILLIS,
                    readyVideosCacheSequence.incrementAndGet()
            ));
            return response;
        }
    }

    @Transactional(readOnly = true)
    public StreamingVideoDto.Response getVideo(Long videoId, boolean adminView) {
        return StreamingVideoDto.fromEntity(findVideo(videoId), adminView);
    }

    @Transactional(readOnly = true)
    public StreamingVideoDto.PlayResponse getPlayInfo(Long videoId) {
        StreamingVideo video = findVideo(videoId);
        if (video.getStatus() != StreamingVideo.Status.READY || !StringUtils.hasText(video.getPlaylistPath())) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "아직 재생 가능한 영상이 아닙니다.");
        }
        return StreamingVideoDto.PlayResponse.builder()
                .videoId(video.getVideoId())
                .title(video.getTitle())
                .playlistUrl("/api/streaming/videos/" + video.getVideoId() + "/hls/index.m3u8")
                .thumbnailUrl(video.getThumbnailPath() == null ? null : "/api/streaming/videos/" + video.getVideoId() + "/thumbnail")
                .durationSeconds(video.getDurationSeconds())
                .status(video.getStatus().name())
                .build();
    }

    public void deleteVideo(Long videoId) {
        StreamingVideo video = findVideo(videoId);
        streamingStorageService.deleteVideoFiles(videoId);
        streamingVideoRepository.delete(video);
        clearReadyVideosCache();
    }

    public StreamingVideoDto.ListResponse importInboxFiles(List<String> fileNames, String description) {
        List<String> selectedFileNames = normalizeInboxFileNames(fileNames);
        if (selectedFileNames.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "가져올 inbox 파일을 하나 이상 선택해주세요.");
        }
        if (selectedFileNames.size() > MAX_BATCH_VIDEO_FILES) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "한 번에 최대 8개 영상만 등록할 수 있습니다.");
        }

        Member loginMember = memberService.loginMemberFindByToken();
        List<StreamingVideoDto.Response> items = new ArrayList<>();
        for (String fileName : selectedFileNames) {
            items.add(importInboxFile(fileName, description, loginMember));
        }
        return new StreamingVideoDto.ListResponse(items);
    }

    @Transactional(readOnly = true)
    public Path resolvePlaylistPath(Long videoId) {
        requireReadyVideo(videoId);
        return streamingStorageService.resolvePlaylistPath(videoId);
    }

    @Transactional(readOnly = true)
    public Path resolveThumbnailPath(Long videoId) {
        StreamingVideo video = requireReadyVideo(videoId);
        if (!StringUtils.hasText(video.getThumbnailPath())) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "아직 썸네일이 준비되지 않았습니다.");
        }
        return streamingStorageService.resolveThumbnailPath(videoId);
    }

    @Transactional(readOnly = true)
    public Path resolveHlsAssetPath(Long videoId, String fileName) {
        requireReadyVideo(videoId);
        return streamingStorageService.resolveHlsAssetPath(videoId, fileName);
    }

    private StreamingVideo findVideo(Long videoId) {
        return streamingVideoRepository.findById(videoId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "영상을 찾을 수 없습니다."));
    }

    private StreamingVideo requireReadyVideo(Long videoId) {
        StreamingVideo video = findVideo(videoId);
        if (video.getStatus() != StreamingVideo.Status.READY) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "아직 스트리밍이 준비되지 않았습니다.");
        }
        return video;
    }

    private String relativeStoragePath(Path path) {
        Path root = streamingStorageService.resolveRoot();
        return root.relativize(path.toAbsolutePath()).toString().replace('\\', '/');
    }

    private StreamingVideoDto.Response createVideoInternal(String title, String description, MultipartFile file, Member loginMember) {
        String normalizedTitle = normalizeVideoTitle(title);
        String normalizedDescription = normalizeVideoDescription(description);
        if (!StringUtils.hasText(title)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "영상 제목을 확인할 수 없습니다.");
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "영상 파일은 필수입니다.");
        }
        if (file.getSize() > streamingProperties.getUpload().getMaxBytes()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "현재는 3GB 이하 영상만 업로드할 수 있습니다.");
        }

        String extension = streamingStorageService.detectExtension(file);

        StreamingVideo video = new StreamingVideo();
        video.setCreatedBy(loginMember);
        video.setTitle(normalizedTitle);
        video.setDescription(normalizedDescription);
        video.setStatus(StreamingVideo.Status.UPLOADING);
        video.setSourceExtension(extension.toLowerCase(Locale.ROOT));
        video.setContentType(file.getContentType());
        video.setFileSize(file.getSize());
        video.setSourcePath("pending");

        StreamingVideo savedVideo = streamingVideoRepository.save(video);
        Path sourcePath = streamingStorageService.saveSourceFile(savedVideo.getVideoId(), extension, file);
        savedVideo.setSourcePath(relativeStoragePath(sourcePath));
        savedVideo.markProcessing();
        streamingVideoRepository.save(savedVideo);
        clearReadyVideosCache();

        queueVideoProcessing(savedVideo.getVideoId());
        return StreamingVideoDto.fromEntity(savedVideo, true);
    }

    private StreamingVideoDto.Response importInboxFile(String fileName, String description, Member loginMember) {
        StreamingStorageService.InboxFileItem inboxFile = streamingStorageService.getInboxFileItem(fileName);
        Path inboxFilePath = streamingStorageService.resolveInboxFile(fileName);

        if (!inboxFile.isReady()) {
            throw new BusinessLogicException(
                    ExceptionCode.INVALID_INPUT_VALUE,
                    StringUtils.hasText(inboxFile.getBlockedReason()) ? inboxFile.getBlockedReason() : "아직 가져올 수 없는 inbox 파일입니다."
            );
        }

        StreamingVideo video = new StreamingVideo();
        video.setCreatedBy(loginMember);
        video.setTitle(normalizeVideoTitle(inboxFile.getTitle()));
        video.setDescription(normalizeVideoDescription(description));
        video.setStatus(StreamingVideo.Status.UPLOADING);
        video.setSourceExtension(inboxFile.getSourceExtension());
        video.setContentType(probeContentType(inboxFilePath));
        video.setFileSize(inboxFile.getFileSize());
        video.setSourcePath("pending");

        StreamingVideo savedVideo = streamingVideoRepository.save(video);
        Path sourcePath = streamingStorageService.moveInboxFileToRaw(savedVideo.getVideoId(), inboxFile.getSourceExtension(), inboxFilePath);
        savedVideo.setSourcePath(relativeStoragePath(sourcePath));
        savedVideo.markProcessing();
        streamingVideoRepository.save(savedVideo);
        clearReadyVideosCache();

        queueVideoProcessing(savedVideo.getVideoId());
        return StreamingVideoDto.fromEntity(savedVideo, true);
    }

    private List<String> normalizeInboxFileNames(List<String> fileNames) {
        if (fileNames == null) {
            return List.of();
        }
        return fileNames.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .collect(Collectors.toList());
    }

    private String deriveTitleFromFilename(String originalFilename) {
        if (!StringUtils.hasText(originalFilename)) {
            return "제목 없는 영상";
        }
        String trimmed = originalFilename.trim();
        int extensionIndex = trimmed.lastIndexOf('.');
        if (extensionIndex <= 0) {
            return trimmed;
        }
        return trimmed.substring(0, extensionIndex);
    }

    private String normalizeVideoTitle(String title) {
        if (!StringUtils.hasText(title)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "video title is required.");
        }
        String normalized = title.trim();
        if (normalized.length() > MAX_VIDEO_TITLE_LENGTH) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "video title exceeds 200 characters.");
        }
        return normalized;
    }

    private String normalizeVideoDescription(String description) {
        if (!StringUtils.hasText(description)) {
            return null;
        }
        String normalized = description.trim();
        if (normalized.length() > MAX_VIDEO_DESCRIPTION_LENGTH) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "video description exceeds 1000 characters.");
        }
        return normalized;
    }

    private String probeContentType(Path sourcePath) {
        try {
            return Files.probeContentType(sourcePath);
        } catch (Exception ignored) {
            return null;
        }
    }

    private void queueVideoProcessing(Long videoId) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    streamingProcessingService.processVideoAsync(videoId);
                }
            });
            return;
        }
        streamingProcessingService.processVideoAsync(videoId);
    }

    public void clearReadyVideosCache() {
        readyVideosCache.clear();
    }

    private boolean isFresh(CachedValue<?> cached, long now) {
        return cached != null && cached.expiresAtMillis > now;
    }

    private void pruneExpiredReadyVideosCache(long now) {
        readyVideosCache.entrySet().removeIf(entry -> !isFresh(entry.getValue(), now));
    }

    private void evictOldestReadyVideoCacheEntry() {
        readyVideosCache.entrySet().stream()
                .min(Comparator.comparingLong(entry -> entry.getValue().sequence))
                .ifPresent(entry -> readyVideosCache.remove(entry.getKey(), entry.getValue()));
    }

    private static class CachedValue<T> {
        private final T value;
        private final long expiresAtMillis;
        private final long sequence;

        private CachedValue(T value, long expiresAtMillis, long sequence) {
            this.value = value;
            this.expiresAtMillis = expiresAtMillis;
            this.sequence = sequence;
        }
    }
}
