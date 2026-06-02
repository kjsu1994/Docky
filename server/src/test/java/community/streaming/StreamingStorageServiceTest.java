package community.streaming;

import community.config.StreamingProperties;
import community.exception.BusinessLogicException;
import community.streaming.service.StreamingStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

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

    private StreamingStorageService service() {
        StreamingProperties properties = new StreamingProperties();
        properties.getStorage().setRoot(tempDir.toString());
        return new StreamingStorageService(properties);
    }
}
