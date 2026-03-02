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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class StreamingVideoService {

    private final StreamingVideoRepository streamingVideoRepository;
    private final MemberService memberService;
    private final StreamingStorageService streamingStorageService;
    private final StreamingProcessingService streamingProcessingService;
    private final StreamingProperties streamingProperties;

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
        List<StreamingVideoDto.Response> items = streamingVideoRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(video -> StreamingVideoDto.fromEntity(video, true))
                .collect(Collectors.toList());
        return new StreamingVideoDto.ListResponse(items);
    }

    @Transactional(readOnly = true)
    public StreamingVideoDto.InboxListResponse getInboxFiles() {
        List<StreamingVideoDto.InboxItemResponse> items = streamingStorageService.scanInboxFiles().stream()
                .map(StreamingVideoDto::fromInboxFile)
                .collect(Collectors.toList());
        return new StreamingVideoDto.InboxListResponse(items);
    }

    @Transactional(readOnly = true)
    public StreamingVideoDto.ListResponse getReadyVideos() {
        List<StreamingVideoDto.Response> items = streamingVideoRepository.findByStatusOrderByCreatedAtDesc(StreamingVideo.Status.READY).stream()
                .map(video -> StreamingVideoDto.fromEntity(video, false))
                .collect(Collectors.toList());
        return new StreamingVideoDto.ListResponse(items);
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
    }

    public StreamingVideoDto.ListResponse importInboxFiles(List<String> fileNames, String description) {
        if (fileNames == null || fileNames.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "가져올 inbox 파일을 하나 이상 선택해주세요.");
        }

        Member loginMember = memberService.loginMemberFindByToken();
        List<StreamingVideoDto.Response> items = new ArrayList<>();
        for (String fileName : fileNames) {
            items.add(importInboxFile(fileName, description, loginMember));
        }
        return new StreamingVideoDto.ListResponse(items);
    }

    @Transactional(readOnly = true)
    public Path resolvePlaylistPath(Long videoId) {
        StreamingVideo video = findVideo(videoId);
        if (video.getStatus() != StreamingVideo.Status.READY) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "아직 스트리밍이 준비되지 않았습니다.");
        }
        return streamingStorageService.resolvePlaylistPath(videoId);
    }

    @Transactional(readOnly = true)
    public Path resolveThumbnailPath(Long videoId) {
        return streamingStorageService.resolveThumbnailPath(videoId);
    }

    @Transactional(readOnly = true)
    public Path resolveHlsAssetPath(Long videoId, String fileName) {
        return streamingStorageService.resolveHlsAssetPath(videoId, fileName);
    }

    private StreamingVideo findVideo(Long videoId) {
        return streamingVideoRepository.findById(videoId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "영상을 찾을 수 없습니다."));
    }

    private String relativeStoragePath(Path path) {
        Path root = streamingStorageService.resolveRoot();
        return root.relativize(path.toAbsolutePath()).toString().replace('\\', '/');
    }

    private StreamingVideoDto.Response createVideoInternal(String title, String description, MultipartFile file, Member loginMember) {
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
        video.setTitle(title);
        video.setDescription(StringUtils.hasText(description) ? description.trim() : null);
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

        queueVideoProcessing(savedVideo.getVideoId());
        return StreamingVideoDto.fromEntity(savedVideo, true);
    }

    private StreamingVideoDto.Response importInboxFile(String fileName, String description, Member loginMember) {
        Path inboxFilePath = streamingStorageService.resolveInboxFile(fileName);
        if (!Files.exists(inboxFilePath) || !Files.isRegularFile(inboxFilePath)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "선택한 inbox 파일을 찾을 수 없습니다.");
        }

        StreamingStorageService.InboxFileItem inboxFile = streamingStorageService.scanInboxFiles().stream()
                .filter(item -> item.getFileName().equals(fileName))
                .findFirst()
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "선택한 inbox 파일을 찾을 수 없습니다."));

        if (!inboxFile.isReady()) {
            throw new BusinessLogicException(
                    ExceptionCode.INVALID_INPUT_VALUE,
                    StringUtils.hasText(inboxFile.getBlockedReason()) ? inboxFile.getBlockedReason() : "아직 가져올 수 없는 inbox 파일입니다."
            );
        }

        StreamingVideo video = new StreamingVideo();
        video.setCreatedBy(loginMember);
        video.setTitle(inboxFile.getTitle());
        video.setDescription(StringUtils.hasText(description) ? description.trim() : null);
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

        queueVideoProcessing(savedVideo.getVideoId());
        return StreamingVideoDto.fromEntity(savedVideo, true);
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
}
