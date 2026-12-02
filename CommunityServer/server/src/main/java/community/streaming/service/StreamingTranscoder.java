package community.streaming.service;

import java.nio.file.Path;

public interface StreamingTranscoder {

    TranscodeResult transcode(Path sourcePath, Path hlsDirectory, Path thumbnailPath, int segmentDurationSeconds) throws Exception;

    class TranscodeResult {
        private final Long durationSeconds;

        public TranscodeResult(Long durationSeconds) {
            this.durationSeconds = durationSeconds;
        }

        public Long getDurationSeconds() {
            return durationSeconds;
        }
    }
}
