package community.streaming.service;

import community.config.StreamingProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FfmpegStreamingTranscoderOutputTest {

    @Test
    void streamingPropertiesProvideBoundedFfmpegTimeoutByDefault() {
        assertThat(new StreamingProperties().getFfmpeg().getTimeoutSeconds()).isEqualTo(10_800L);
    }

    @Test
    void commandOutputKeepsOnlyBoundedTail() {
        StringBuilder output = new StringBuilder();
        FfmpegStreamingTranscoder.appendBoundedCommandOutput(
                output,
                "a".repeat(FfmpegStreamingTranscoder.MAX_COMMAND_OUTPUT_CHARS)
        );

        FfmpegStreamingTranscoder.appendBoundedCommandOutput(output, "tail");

        assertThat(output).hasSize(FfmpegStreamingTranscoder.MAX_COMMAND_OUTPUT_CHARS);
        assertThat(output.toString()).endsWith("tail");
    }

    @Test
    void commandOutputHandlesSingleChunkLargerThanLimit() {
        StringBuilder output = new StringBuilder("prefix");

        FfmpegStreamingTranscoder.appendBoundedCommandOutput(
                output,
                "b".repeat(FfmpegStreamingTranscoder.MAX_COMMAND_OUTPUT_CHARS + 10)
        );

        assertThat(output).hasSize(FfmpegStreamingTranscoder.MAX_COMMAND_OUTPUT_CHARS);
        assertThat(output.toString()).doesNotContain("prefix");
    }
}
