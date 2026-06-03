package community.invest.service;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class KisSymbolDirectoryTimeoutTest {

    @Test
    void kisMasterDirectoryDownloadsUseExplicitTimeouts() throws Exception {
        assertTimeoutContract("src/main/java/community/invest/service/KisDomesticSymbolDirectoryService.java");
        assertTimeoutContract("src/main/java/community/invest/service/KisOverseasSymbolDirectoryService.java");
    }

    @Test
    void kisMasterDirectoryDownloadsAndParsingAreBounded() throws Exception {
        assertBoundedReadContract("src/main/java/community/invest/service/KisDomesticSymbolDirectoryService.java");
        assertBoundedReadContract("src/main/java/community/invest/service/KisOverseasSymbolDirectoryService.java");
    }

    private void assertTimeoutContract(String sourcePath) throws Exception {
        String source = Files.readString(Path.of(sourcePath));

        assertThat(source)
                .contains(
                        "MASTER_CONNECT_TIMEOUT_MS",
                        "MASTER_READ_TIMEOUT_MS",
                        "URLConnection connection = new URL(url).openConnection();",
                        "connection.setConnectTimeout(MASTER_CONNECT_TIMEOUT_MS);",
                        "connection.setReadTimeout(MASTER_READ_TIMEOUT_MS);"
                )
                .doesNotContain("new URL(url).openStream()");
    }

    private void assertBoundedReadContract(String sourcePath) throws Exception {
        String source = Files.readString(Path.of(sourcePath));

        assertThat(source)
                .contains(
                        "BoundedInputStream",
                        "MASTER_ZIP_MAX_BYTES",
                        "MASTER_ZIP_MAX_ENTRIES",
                        "MASTER_MAX_LINES",
                        "MASTER_MAX_LINE_CHARS",
                        "connection.getContentLengthLong()",
                        "readBoundedLine(reader)",
                        "zipInputStream.closeEntry()"
                )
                .doesNotContain(".readLine()");
    }
}
