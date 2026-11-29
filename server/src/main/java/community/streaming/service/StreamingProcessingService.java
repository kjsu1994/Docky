package community.streaming.service;

import community.config.StreamingProperties;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.streaming.entity.StreamingVideo;
import community.streaming.repository.StreamingVideoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.nio.file.Path;

@Service
@RequiredArgsConstructor
public class StreamingProcessingService {

    private final StreamingVideoRepository streamingVideoRepository;
    private final StreamingStorageService streamingStorageService;
    private final StreamingTranscoder streamingTranscoder;
    private final StreamingProperties streamingProperties;

    @Autowired(required = false)
    private TransactionOperations transactionOperations;

    @Autowired(required = false)
    private ApplicationEventPublisher eventPublisher;

    @Async("streamingTaskExecutor")
    public void processVideoAsync(Long videoId) {
        // 1단계: PROCESSING 상태 전환만 짧은 트랜잭션으로 즉시 커밋해 FFmpeg 실행 동안 DB 커넥션을 점유하지 않는다.
        String storedSourcePath = txOps().execute(status -> {
            StreamingVideo video = streamingVideoRepository.findById(videoId)
                    .orElseThrow(() -> new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "영상을 찾을 수 없습니다."));
            video.markProcessing();
            streamingVideoRepository.save(video);
            return video.getSourcePath();
        });

        try {
            // 2단계: 장시간(최대 수 시간) 소요되는 FFmpeg 변환은 트랜잭션 바깥에서 수행한다.
            Path sourcePath = streamingStorageService.resolveSourcePath(storedSourcePath);
            Path hlsDirectory = streamingStorageService.prepareHlsDirectory(videoId);
            Path thumbnailPath = streamingStorageService.prepareThumbnailPath(videoId);

            StreamingTranscoder.TranscodeResult result = streamingTranscoder.transcode(
                    sourcePath,
                    hlsDirectory,
                    thumbnailPath,
                    streamingProperties.getHls().getSegmentDuration()
            );

            // 3단계: 변환 결과를 짧은 트랜잭션으로 반영한다.
            txOps().executeWithoutResult(status -> {
                StreamingVideo video = streamingVideoRepository.findById(videoId).orElse(null);
                if (video == null) {
                    return;
                }
                video.markReady(
                        "hls/" + videoId + "/index.m3u8",
                        "thumb/" + videoId + "/thumbnail.jpg",
                        result.getDurationSeconds()
                );
                streamingVideoRepository.save(video);
            });
            publishStatusChanged(videoId);
        } catch (Exception exception) {
            String failureReason = exception.getMessage();
            if (failureReason != null && failureReason.length() > 2000) {
                failureReason = failureReason.substring(0, 2000);
            }
            final String resolvedReason = failureReason == null ? "알 수 없는 변환 오류가 발생했습니다." : failureReason;
            txOps().executeWithoutResult(status -> {
                StreamingVideo video = streamingVideoRepository.findById(videoId).orElse(null);
                if (video == null) {
                    return;
                }
                video.markFailed(resolvedReason);
                streamingVideoRepository.save(video);
            });
            publishStatusChanged(videoId);
        }
    }

    private TransactionOperations txOps() {
        return transactionOperations != null ? transactionOperations : TransactionOperations.withoutTransaction();
    }

    private void publishStatusChanged(Long videoId) {
        if (eventPublisher != null) {
            eventPublisher.publishEvent(new VideoStatusChangedEvent(videoId));
        }
    }

    public static class VideoStatusChangedEvent {
        private final Long videoId;

        public VideoStatusChangedEvent(Long videoId) {
            this.videoId = videoId;
        }

        public Long getVideoId() {
            return videoId;
        }
    }
}
