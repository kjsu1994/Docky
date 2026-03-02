package community.streaming.service;

import community.config.StreamingProperties;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.streaming.entity.StreamingVideo;
import community.streaming.repository.StreamingVideoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;

@Service
@RequiredArgsConstructor
public class StreamingProcessingService {

    private final StreamingVideoRepository streamingVideoRepository;
    private final StreamingStorageService streamingStorageService;
    private final StreamingTranscoder streamingTranscoder;
    private final StreamingProperties streamingProperties;

    @Async("streamingTaskExecutor")
    @Transactional
    public void processVideoAsync(Long videoId) {
        StreamingVideo video = streamingVideoRepository.findById(videoId)
                .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "영상을 찾을 수 없습니다."));

        try {
            video.markProcessing();
            streamingVideoRepository.save(video);

            Path sourcePath = streamingStorageService.resolveSourcePath(video.getSourcePath());
            Path hlsDirectory = streamingStorageService.prepareHlsDirectory(videoId);
            Path thumbnailPath = streamingStorageService.prepareThumbnailPath(videoId);

            StreamingTranscoder.TranscodeResult result = streamingTranscoder.transcode(
                    sourcePath,
                    hlsDirectory,
                    thumbnailPath,
                    streamingProperties.getHls().getSegmentDuration()
            );

            video.markReady(
                    "hls/" + videoId + "/index.m3u8",
                    "thumb/" + videoId + "/thumbnail.jpg",
                    result.getDurationSeconds()
            );
            streamingVideoRepository.save(video);
        } catch (Exception exception) {
            String failureReason = exception.getMessage();
            if (failureReason != null && failureReason.length() > 2000) {
                failureReason = failureReason.substring(0, 2000);
            }
            video.markFailed(failureReason == null ? "알 수 없는 변환 오류가 발생했습니다." : failureReason);
            streamingVideoRepository.save(video);
        }
    }
}
