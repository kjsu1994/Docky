package community.streaming.service;

import com.amazonaws.HttpMethod;
import com.amazonaws.services.s3.AmazonS3Client;
import com.amazonaws.services.s3.model.GeneratePresignedUrlRequest;
import com.amazonaws.services.s3.model.ObjectMetadata;
import com.amazonaws.services.s3.model.S3Object;
import community.config.StreamingProperties;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.service.MemberService;
import community.streaming.dto.StreamingVideoDto;
import community.streaming.entity.StreamingVideo;
import community.streaming.repository.StreamingVideoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Service
public class StreamingVideoService {

    private static final String READY_VIDEOS_CACHE_KEY = "ready-videos";
    private static final long READY_VIDEOS_CACHE_TTL_MILLIS = 5_000L;
    private static final int READY_VIDEOS_CACHE_MAX_KEYS = 64;
    private static final long READY_VIDEO_META_CACHE_TTL_MILLIS = 60_000L;
    private static final int READY_VIDEO_META_CACHE_MAX_KEYS = 512;
    private static final int DEFAULT_READY_VIDEO_PAGE_SIZE = 24;
    private static final int MAX_READY_VIDEO_PAGE_SIZE = 50;
    private static final int DEFAULT_ADMIN_VIDEO_PAGE_SIZE = 50;
    private static final int MAX_ADMIN_VIDEO_PAGE_SIZE = 100;
    private static final int MAX_BATCH_VIDEO_FILES = 8;
    private static final int MAX_INBOX_LIST_FILES = 100;
    private static final int MAX_VIDEO_TITLE_LENGTH = 200;
    private static final int MAX_VIDEO_DESCRIPTION_LENGTH = 1000;
    private static final String DIRECT_UPLOAD_OBJECT_PREFIX = "streaming/direct/";
    private static final int MIN_PRESIGNED_EXPIRE_MINUTES = 1;
    private static final int MAX_PRESIGNED_EXPIRE_MINUTES = 120;

    @Value("${cloud.aws.s3.bucket}")
    private String s3Bucket;

    private final StreamingVideoRepository streamingVideoRepository;
    private final MemberService memberService;
    private final StreamingStorageService streamingStorageService;
    private final StreamingProcessingService streamingProcessingService;
    private final AmazonS3Client amazonS3Client;
    private final AmazonS3Client publicPresignS3Client;
    private final StreamingProperties streamingProperties;
    private final Object readyVideosCacheLock = new Object();
    private final Map<String, CachedValue<StreamingVideoDto.ListResponse>> readyVideosCache = new ConcurrentHashMap<>();
    private final Map<Long, CachedReadyVideoMeta> readyVideoMetaCache = new ConcurrentHashMap<>();
    private final AtomicLong readyVideosCacheSequence = new AtomicLong();

    @Autowired(required = false)
    private TransactionOperations transactionOperations;

    public StreamingVideoService(StreamingVideoRepository streamingVideoRepository,
                                 MemberService memberService,
                                 StreamingStorageService streamingStorageService,
                                 StreamingProcessingService streamingProcessingService,
                                 AmazonS3Client amazonS3Client,
                                 @Qualifier("publicPresignS3Client") AmazonS3Client publicPresignS3Client,
                                 StreamingProperties streamingProperties) {
        this.streamingVideoRepository = streamingVideoRepository;
        this.memberService = memberService;
        this.streamingStorageService = streamingStorageService;
        this.streamingProcessingService = streamingProcessingService;
        this.amazonS3Client = amazonS3Client;
        this.publicPresignS3Client = publicPresignS3Client;
        this.streamingProperties = streamingProperties;
    }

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

    public StreamingVideoDto.DirectUploadResponse createDirectUpload(StreamingVideoDto.DirectUploadRequest request) {
        String fileName = request == null ? null : request.getFileName();
        long fileSize = requireValidStreamingFileSize(request == null ? null : request.getFileSize());
        String extension = streamingStorageService.detectExtension(fileName).toLowerCase(Locale.ROOT);
        String objectKey = DIRECT_UPLOAD_OBJECT_PREFIX + UUID.randomUUID() + "." + extension;
        int expireMinutes = safePresignedExpireMinutes();
        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(expireMinutes);
        Date expiration = Date.from(expiresAt.atZone(ZoneId.systemDefault()).toInstant());

        GeneratePresignedUrlRequest presignedRequest = new GeneratePresignedUrlRequest(s3Bucket, objectKey)
                .withMethod(HttpMethod.PUT)
                .withExpiration(expiration);
        URL uploadUrl = publicPresignS3Client.generatePresignedUrl(presignedRequest);

        StreamingVideoDto.DirectUploadResponse response = new StreamingVideoDto.DirectUploadResponse();
        response.setUploadUrl(uploadUrl.toString());
        response.setMethod("PUT");
        response.setObjectKey(objectKey);
        response.setExpiresAt(expiresAt);
        response.setMaxBytes(streamingProperties.getUpload().getMaxBytes());
        response.setHeaders(Map.of());
        return response;
    }

    public StreamingVideoDto.Response completeDirectUpload(StreamingVideoDto.DirectUploadCompleteRequest request) {
        String objectKey = normalizeDirectUploadObjectKey(request == null ? null : request.getObjectKey());
        String fileName = request.getFileName();
        String extension = streamingStorageService.detectExtension(fileName).toLowerCase(Locale.ROOT);
        long declaredFileSize = requireValidStreamingFileSize(request.getFileSize());
        ObjectMetadata metadata = requireDirectUploadMetadata(objectKey);
        long actualFileSize = metadata.getContentLength() > 0 ? metadata.getContentLength() : declaredFileSize;
        requireValidStreamingFileSize(actualFileSize);

        Member loginMember = memberService.loginMemberFindByToken();
        String resolvedTitle = StringUtils.hasText(request.getTitle())
                ? request.getTitle()
                : deriveTitleFromFilename(fileName);
        StreamingVideo savedVideo = txOps().execute(status -> {
            StreamingVideo video = new StreamingVideo();
            video.setCreatedBy(loginMember);
            video.setTitle(normalizeVideoTitle(resolvedTitle));
            video.setDescription(normalizeVideoDescription(request.getDescription()));
            video.setStatus(StreamingVideo.Status.UPLOADING);
            video.setSourceExtension(extension);
            video.setContentType(resolveDirectContentType(metadata, request.getContentType()));
            video.setFileSize(actualFileSize);
            video.setSourcePath("pending");
            return streamingVideoRepository.save(video);
        });

        // 대용량(최대 3GB) S3 스트림 복사는 DB 트랜잭션 바깥에서 수행해 커넥션 고갈을 방지한다.
        S3Object uploadedObject = amazonS3Client.getObject(s3Bucket, objectKey);
        if (uploadedObject == null || uploadedObject.getObjectContent() == null) {
            markUploadFailedQuietly(savedVideo.getVideoId(), "direct upload object cannot be read.");
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "direct upload object cannot be read.");
        }
        Path sourcePath;
        boolean copied = false;
        try (InputStream inputStream = uploadedObject.getObjectContent()) {
            sourcePath = streamingStorageService.saveSourceStream(savedVideo.getVideoId(), extension, inputStream);
            copied = true;
        } catch (IOException e) {
            markUploadFailedQuietly(savedVideo.getVideoId(), "failed to read direct upload object.");
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "failed to read direct upload object.");
        } finally {
            if (copied) {
                deleteDirectUploadObject(objectKey);
            }
        }

        final String relativePath = relativeStoragePath(sourcePath);
        StreamingVideo updatedVideo = txOps().execute(status -> {
            StreamingVideo managed = streamingVideoRepository.findById(savedVideo.getVideoId()).orElse(savedVideo);
            managed.setSourcePath(relativePath);
            managed.markProcessing();
            return streamingVideoRepository.save(managed);
        });

        clearReadyVideosCache();
        queueVideoProcessing(updatedVideo.getVideoId());
        return StreamingVideoDto.fromEntity(updatedVideo, true);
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
        StreamingVideo video = txOps().execute(status -> findVideo(videoId));
        streamingStorageService.deleteVideoFiles(videoId);
        txOps().executeWithoutResult(status -> streamingVideoRepository.delete(video));
        readyVideoMetaCache.remove(videoId);
        clearReadyVideosCache();
    }

    @EventListener
    public void onVideoStatusChanged(StreamingProcessingService.VideoStatusChangedEvent event) {
        if (event != null && event.getVideoId() != null) {
            readyVideoMetaCache.remove(event.getVideoId());
        }
        clearReadyVideosCache();
    }

    private TransactionOperations txOps() {
        return transactionOperations != null ? transactionOperations : TransactionOperations.withoutTransaction();
    }

    private void markUploadFailedQuietly(Long videoId, String reason) {
        if (videoId == null) {
            return;
        }
        try {
            txOps().executeWithoutResult(status -> streamingVideoRepository.findById(videoId).ifPresent(video -> {
                video.markFailed(reason);
                streamingVideoRepository.save(video);
            }));
        } catch (Exception ignored) {
            // 실패 상태 기록 중 오류가 원 예외를 덮지 않도록 무시한다.
        }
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

    public Path resolvePlaylistPath(Long videoId) {
        requireReadyVideoMeta(videoId);
        return streamingStorageService.resolvePlaylistPath(videoId);
    }

    public Path resolveThumbnailPath(Long videoId) {
        CachedReadyVideoMeta meta = requireReadyVideoMeta(videoId);
        if (!meta.hasThumbnail) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "아직 썸네일이 준비되지 않았습니다.");
        }
        return streamingStorageService.resolveThumbnailPath(videoId);
    }

    public Path resolveHlsAssetPath(Long videoId, String fileName) {
        requireReadyVideoMeta(videoId);
        return streamingStorageService.resolveHlsAssetPath(videoId, fileName);
    }

    private StreamingVideo findVideo(Long videoId) {
        return streamingVideoRepository.findById(videoId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "영상을 찾을 수 없습니다."));
    }

    private CachedReadyVideoMeta requireReadyVideoMeta(Long videoId) {
        long now = System.currentTimeMillis();
        CachedReadyVideoMeta cached = videoId == null ? null : readyVideoMetaCache.get(videoId);
        if (cached != null && cached.expiresAtMillis > now) {
            return cached;
        }
        StreamingVideo video = txOps().execute(status -> requireReadyVideo(videoId));
        CachedReadyVideoMeta fresh = new CachedReadyVideoMeta(
                StringUtils.hasText(video.getThumbnailPath()),
                now + READY_VIDEO_META_CACHE_TTL_MILLIS
        );
        if (videoId != null) {
            if (readyVideoMetaCache.size() >= READY_VIDEO_META_CACHE_MAX_KEYS) {
                readyVideoMetaCache.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis <= now);
                if (readyVideoMetaCache.size() >= READY_VIDEO_META_CACHE_MAX_KEYS) {
                    readyVideoMetaCache.clear();
                }
            }
            readyVideoMetaCache.put(videoId, fresh);
        }
        return fresh;
    }

    private static class CachedReadyVideoMeta {
        private final boolean hasThumbnail;
        private final long expiresAtMillis;

        private CachedReadyVideoMeta(boolean hasThumbnail, long expiresAtMillis) {
            this.hasThumbnail = hasThumbnail;
            this.expiresAtMillis = expiresAtMillis;
        }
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

        StreamingVideo savedVideo = txOps().execute(status -> {
            StreamingVideo video = new StreamingVideo();
            video.setCreatedBy(loginMember);
            video.setTitle(normalizedTitle);
            video.setDescription(normalizedDescription);
            video.setStatus(StreamingVideo.Status.UPLOADING);
            video.setSourceExtension(extension.toLowerCase(Locale.ROOT));
            video.setContentType(file.getContentType());
            video.setFileSize(file.getSize());
            video.setSourcePath("pending");
            return streamingVideoRepository.save(video);
        });

        Path sourcePath;
        try {
            sourcePath = streamingStorageService.saveSourceFile(savedVideo.getVideoId(), extension, file);
        } catch (RuntimeException ex) {
            markUploadFailedQuietly(savedVideo.getVideoId(), ex.getMessage());
            throw ex;
        }
        final String relativePath = relativeStoragePath(sourcePath);
        StreamingVideo updatedVideo = txOps().execute(status -> {
            StreamingVideo managed = streamingVideoRepository.findById(savedVideo.getVideoId()).orElse(savedVideo);
            managed.setSourcePath(relativePath);
            managed.markProcessing();
            return streamingVideoRepository.save(managed);
        });
        clearReadyVideosCache();

        queueVideoProcessing(updatedVideo.getVideoId());
        return StreamingVideoDto.fromEntity(updatedVideo, true);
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

        StreamingVideo savedVideo = txOps().execute(status -> {
            StreamingVideo video = new StreamingVideo();
            video.setCreatedBy(loginMember);
            video.setTitle(normalizeVideoTitle(inboxFile.getTitle()));
            video.setDescription(normalizeVideoDescription(description));
            video.setStatus(StreamingVideo.Status.UPLOADING);
            video.setSourceExtension(inboxFile.getSourceExtension());
            video.setContentType(probeContentType(inboxFilePath));
            video.setFileSize(inboxFile.getFileSize());
            video.setSourcePath("pending");
            return streamingVideoRepository.save(video);
        });

        Path sourcePath;
        try {
            sourcePath = streamingStorageService.moveInboxFileToRaw(savedVideo.getVideoId(), inboxFile.getSourceExtension(), inboxFilePath);
        } catch (RuntimeException ex) {
            markUploadFailedQuietly(savedVideo.getVideoId(), ex.getMessage());
            throw ex;
        }
        final String relativePath = relativeStoragePath(sourcePath);
        StreamingVideo updatedVideo = txOps().execute(status -> {
            StreamingVideo managed = streamingVideoRepository.findById(savedVideo.getVideoId()).orElse(savedVideo);
            managed.setSourcePath(relativePath);
            managed.markProcessing();
            return streamingVideoRepository.save(managed);
        });
        clearReadyVideosCache();

        queueVideoProcessing(updatedVideo.getVideoId());
        return StreamingVideoDto.fromEntity(updatedVideo, true);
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

    private long requireValidStreamingFileSize(Long fileSize) {
        if (fileSize == null || fileSize <= 0) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "video file is required.");
        }
        if (fileSize > streamingProperties.getUpload().getMaxBytes()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "streaming video must be 3GB or smaller.");
        }
        return fileSize;
    }

    private int safePresignedExpireMinutes() {
        int configured = streamingProperties.getUpload().getPresignedExpireMinutes();
        return Math.min(Math.max(configured, MIN_PRESIGNED_EXPIRE_MINUTES), MAX_PRESIGNED_EXPIRE_MINUTES);
    }

    private String normalizeDirectUploadObjectKey(String objectKey) {
        if (!StringUtils.hasText(objectKey)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "direct upload object key is required.");
        }
        String trimmed = objectKey.trim();
        if (!trimmed.startsWith(DIRECT_UPLOAD_OBJECT_PREFIX)
                || trimmed.contains("\\")
                || trimmed.contains("..")
                || trimmed.endsWith("/")
                || trimmed.length() > 1000) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "invalid direct upload object key.");
        }
        return trimmed;
    }

    private ObjectMetadata requireDirectUploadMetadata(String objectKey) {
        if (!amazonS3Client.doesObjectExist(s3Bucket, objectKey)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "direct upload object was not found.");
        }
        ObjectMetadata metadata = amazonS3Client.getObjectMetadata(s3Bucket, objectKey);
        if (metadata == null) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "direct upload object metadata was not found.");
        }
        return metadata;
    }

    private String resolveDirectContentType(ObjectMetadata metadata, String requestedContentType) {
        if (metadata != null && StringUtils.hasText(metadata.getContentType())) {
            return metadata.getContentType();
        }
        return StringUtils.hasText(requestedContentType) ? requestedContentType.trim() : null;
    }

    private void deleteDirectUploadObject(String objectKey) {
        try {
            amazonS3Client.deleteObject(s3Bucket, objectKey);
        } catch (Exception ignored) {
            // Temporary upload cleanup is best-effort; the completed video source has already been copied.
        }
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
