package community.streaming.service;

import community.config.StreamingProperties;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@Component
@RequiredArgsConstructor
public class FfmpegStreamingTranscoder implements StreamingTranscoder {

    static final int MAX_COMMAND_OUTPUT_CHARS = 64 * 1024;

    private final StreamingProperties streamingProperties;

    @Override
    public TranscodeResult transcode(Path sourcePath, Path hlsDirectory, Path thumbnailPath, int segmentDurationSeconds) throws Exception {
        Files.createDirectories(hlsDirectory);
        Files.createDirectories(thumbnailPath.getParent());

        Path playlistPath = hlsDirectory.resolve("index.m3u8");
        Path segmentPattern = hlsDirectory.resolve("segment_%05d.ts");

        runCommand(buildHlsCommand(sourcePath, playlistPath, segmentPattern, segmentDurationSeconds));
        runThumbnailCommand(sourcePath, thumbnailPath);

        if (!Files.exists(playlistPath)) {
            throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "HLS 플레이리스트를 생성하지 못했습니다.");
        }

        return new TranscodeResult(probeDurationSeconds(sourcePath));
    }

    private List<String> buildHlsCommand(Path sourcePath, Path playlistPath, Path segmentPattern, int segmentDurationSeconds) {
        List<String> command = new ArrayList<>();
        command.add(streamingProperties.getFfmpeg().getBinary());
        command.add("-y");
        command.add("-i");
        command.add(sourcePath.toString());
        command.add("-map");
        command.add("0:v:0");
        command.add("-map");
        command.add("0:a:0?");
        command.add("-c:v");
        command.add("libx264");
        command.add("-preset");
        command.add("veryfast");
        command.add("-crf");
        command.add("20");   //화질 0에 가까울수록 좋음
        command.add("-c:a");
        command.add("aac");
        command.add("-b:a");
        command.add("128k");
        command.add("-ac");
        command.add("2");
        command.add("-sn");
        command.add("-hls_time");
        command.add(String.valueOf(segmentDurationSeconds));
        command.add("-hls_playlist_type");
        command.add("vod");
        command.add("-hls_list_size");
        command.add("0");
        command.add("-hls_segment_filename");
        command.add(segmentPattern.toString());
        command.add(playlistPath.toString());
        return command;
    }

    private void runThumbnailCommand(Path sourcePath, Path thumbnailPath) throws Exception {
        List<String> command = List.of(
                streamingProperties.getFfmpeg().getBinary(),
                "-y",
                "-ss", "00:00:01",
                "-i", sourcePath.toString(),
                "-vframes", "1",
                "-q:v", "2",
                thumbnailPath.toString()
        );
        try {
            runCommand(command);
        } catch (Exception ignored) {
            List<String> fallback = List.of(
                    streamingProperties.getFfmpeg().getBinary(),
                    "-y",
                    "-i", sourcePath.toString(),
                    "-vframes", "1",
                    "-q:v", "2",
                    thumbnailPath.toString()
            );
            runCommand(fallback);
        }
    }

    private Long probeDurationSeconds(Path sourcePath) {
        List<String> command = List.of(
                streamingProperties.getFfmpeg().getFfprobeBinary(),
                "-v", "error",
                "-show_entries", "format=duration",
                "-of", "default=noprint_wrappers=1:nokey=1",
                sourcePath.toString()
        );
        try {
            String output = runCommand(command).trim();
            if (output.isBlank()) {
                return null;
            }
            double seconds = Double.parseDouble(output);
            return Math.max(1L, Math.round(seconds));
        } catch (Exception ignored) {
            return null;
        }
    }

    private String runCommand(List<String> command) throws Exception {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        StringBuilder builderOutput = new StringBuilder();
        AtomicReference<Exception> outputReadError = new AtomicReference<>();
        Thread outputReader = new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    synchronized (builderOutput) {
                        appendBoundedCommandOutput(builderOutput, line + System.lineSeparator());
                    }
                }
            } catch (Exception ex) {
                outputReadError.set(ex);
            }
        }, "ffmpeg-output-reader");
        outputReader.setDaemon(true);
        outputReader.start();

        long timeoutSeconds = commandTimeoutSeconds();
        boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            outputReader.join(1_000L);
            throw new BusinessLogicException(
                    ExceptionCode.INTERNAL_SERVER_ERROR,
                    "ffmpeg command timed out after " + timeoutSeconds + " seconds. " + commandOutputTail(builderOutput)
            );
        }

        outputReader.join(1_000L);
        if (outputReadError.get() != null) {
            throw outputReadError.get();
        }

        String output;
        synchronized (builderOutput) {
            output = builderOutput.toString();
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            String normalized = output.length() > 1200 ? output.substring(output.length() - 1200) : output;
            throw new BusinessLogicException(
                    ExceptionCode.INTERNAL_SERVER_ERROR,
                    "ffmpeg 변환이 실패했습니다. " + normalized.toLowerCase(Locale.ROOT)
            );
        }
        return output;
    }

    private long commandTimeoutSeconds() {
        long configured = streamingProperties.getFfmpeg().getTimeoutSeconds();
        return Math.max(30L, configured);
    }

    private String commandOutputTail(StringBuilder output) {
        synchronized (output) {
            String value = output.toString();
            return value.length() > 1200 ? value.substring(value.length() - 1200) : value;
        }
    }

    static void appendBoundedCommandOutput(StringBuilder output, String chunk) {
        if (chunk == null || chunk.isEmpty()) {
            return;
        }
        int combinedLength = output.length() + chunk.length();
        if (combinedLength > MAX_COMMAND_OUTPUT_CHARS) {
            int deleteCount = combinedLength - MAX_COMMAND_OUTPUT_CHARS;
            if (deleteCount >= output.length()) {
                output.setLength(0);
                output.append(chunk.substring(Math.max(0, chunk.length() - MAX_COMMAND_OUTPUT_CHARS)));
                return;
            }
            output.delete(0, deleteCount);
        }
        output.append(chunk);
    }
}
