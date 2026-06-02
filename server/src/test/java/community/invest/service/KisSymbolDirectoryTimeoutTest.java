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
}
