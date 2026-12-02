package community.streaming;

import community.config.StreamingProperties;
import community.exception.BusinessLogicException;
import community.streaming.service.StreamingStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StreamingStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void hlsAssetPathAllowsOnlyGeneratedSegmentFiles() {
        StreamingStorageService service = service();

        Path resolved = service.resolveHlsAssetPath(7L, "segment_00000.ts");

        assertThat(resolved).isEqualTo(tempDir.resolve("hls").resolve("7").resolve("segment_00000.ts").toAbsolutePath());
    }

    @Test
    void hlsAssetPathRejectsPlaylistAndUnexpectedFiles() {
        StreamingStorageService service = service();

        assertThatThrownBy(() -> service.resolveHlsAssetPath(7L, "index.m3u8"))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("잘못된 스트리밍 파일 경로입니다.");
        assertThatThrownBy(() -> service.resolveHlsAssetPath(7L, "debug.txt"))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("잘못된 스트리밍 파일 경로입니다.");
        assertThatThrownBy(() -> service.resolveHlsAssetPath(7L, "../segment_00000.ts"))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("잘못된 스트리밍 파일 경로입니다.");
        assertThatThrownBy(() -> service.resolveHlsAssetPath(7L, "nested/segment_00000.ts"))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("잘못된 스트리밍 파일 경로입니다.");
        assertThatThrownBy(() -> service.resolveHlsAssetPath(7L, "segment_00000.ts "))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessage("잘못된 스트리밍 파일 경로입니다.");
    }

    @Test
    void inboxScanCapsLargeInternalLimitToLatestHundredFiles() throws Exception {
        StreamingStorageService service = service();
        Path inboxDir = service.resolveInboxDirectory();
        Files.createDirectories(inboxDir);

        Instant baseTime = Instant.now().minusSeconds(300);
        for (int index = 0; index < 105; index++) {
            Path file = inboxDir.resolve(String.format("video-%03d.mp4", index));
            Files.write(file, ("video-" + index).getBytes(StandardCharsets.UTF_8));
            Files.setLastModifiedTime(file, FileTime.from(baseTime.plusSeconds(index)));
        }

        List<StreamingStorageService.InboxFileItem> items = service.scanInboxFiles(500);

        assertThat(items).hasSize(100);
        assertThat(items.get(0).getFileName()).isEqualTo("video-104.mp4");
        assertThat(items.get(99).getFileName()).isEqualTo("video-005.mp4");
        assertThat(items)
                .extracting(StreamingStorageService.InboxFileItem::getFileName)
                .doesNotContain("video-004.mp4");
    }

    private StreamingStorageService service() {
        StreamingProperties properties = new StreamingProperties();
        properties.getStorage().setRoot(tempDir.toString());
        return new StreamingStorageService(properties);
    }
}
