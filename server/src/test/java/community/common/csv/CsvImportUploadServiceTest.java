package community.common.csv;

import community.exception.BusinessLogicException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvImportUploadServiceTest {
    @TempDir
    Path tempDir;

    private final CsvImportUploadService service = new CsvImportUploadService();

    @Test
    void savesUploadedCsvUnderFacilityImportDirectory() throws Exception {
        Path configuredCsvPath = tempDir.resolve("Parking_Dataset.csv");
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "parking source.csv",
                "text/csv",
                "header\nvalue\n".getBytes()
        );

        Path savedPath = service.saveUploadedCsv(file, "parking", configuredCsvPath.toString());

        assertThat(savedPath).startsWith(tempDir.resolve("imports").resolve("parking"));
        assertThat(savedPath.getFileName().toString()).endsWith(".csv");
        assertThat(Files.readString(savedPath)).isEqualTo("header\nvalue\n");
    }

    @Test
    void rejectsNonCsvUpload() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "parking.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                new byte[]{1, 2, 3}
        );

        assertThatThrownBy(() -> service.saveUploadedCsv(file, "parking", tempDir.resolve("Parking_Dataset.csv").toString()))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessageContaining("only .csv files");
    }
}
