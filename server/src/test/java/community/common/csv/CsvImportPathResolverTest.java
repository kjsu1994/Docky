package community.common.csv;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CsvImportPathResolverTest {

    @TempDir
    Path tempDir;

    @Test
    void resolvesExistingCsvInsideConfiguredDirectory() throws Exception {
        Path importRoot = Files.createDirectory(tempDir.resolve("csv"));
        Path csv = Files.writeString(importRoot.resolve("Parking_Dataset.csv"), "header\n");

        Path resolved = CsvImportPathResolver.resolveExistingCsv(
                csv.toString(),
                "not found",
                importRoot.resolve("default.csv").toString()
        );

        assertThat(resolved).isEqualTo(csv.toRealPath());
    }

    @Test
    void resolvesFileNameAgainstConfiguredDirectory() throws Exception {
        Path importRoot = Files.createDirectory(tempDir.resolve("csv"));
        Path csv = Files.writeString(importRoot.resolve("Restroom_Dataset.csv"), "header\n");

        Path resolved = CsvImportPathResolver.resolveExistingCsv(
                "Restroom_Dataset.csv",
                "not found",
                importRoot.resolve("default.csv").toString()
        );

        assertThat(resolved).isEqualTo(csv.toRealPath());
    }

    @Test
    void rejectsExistingCsvOutsideConfiguredDirectory() throws Exception {
        Path importRoot = Files.createDirectory(tempDir.resolve("csv"));
        Path outside = Files.writeString(tempDir.resolve("secret.csv"), "secret\n");

        assertInvalidCsvPath(() -> CsvImportPathResolver.resolveExistingCsv(
                outside.toString(),
                "not found",
                importRoot.resolve("default.csv").toString()
        ));
    }

    @Test
    void rejectsNonCsvFileExtension() throws Exception {
        Path importRoot = Files.createDirectory(tempDir.resolve("csv"));
        Path txt = Files.writeString(importRoot.resolve("Library_Dataset.txt"), "header\n");

        assertInvalidCsvPath(() -> CsvImportPathResolver.resolveExistingCsv(
                txt.toString(),
                "not found",
                importRoot.resolve("default.csv").toString()
        ));
    }

    @Test
    void rejectsOverlongCsvPathBeforeFilesystemResolution() throws Exception {
        Path importRoot = Files.createDirectory(tempDir.resolve("csv"));
        String overlongPath = "a".repeat(513) + ".csv";

        assertInvalidCsvPath(() -> CsvImportPathResolver.resolveExistingCsv(
                overlongPath,
                "not found",
                importRoot.resolve("default.csv").toString()
        ));
    }

    @Test
    void rejectsPathTraversalOutsideConfiguredDirectory() throws Exception {
        Path importRoot = Files.createDirectory(tempDir.resolve("csv"));
        Path outside = Files.writeString(tempDir.resolve("Bunker_Dataset.csv"), "header\n");
        Path traversal = importRoot.resolve("..").resolve(outside.getFileName());

        assertInvalidCsvPath(() -> CsvImportPathResolver.resolveExistingCsv(
                traversal.toString(),
                "not found",
                importRoot.resolve("default.csv").toString()
        ));
    }

    private void assertInvalidCsvPath(ThrowingRunnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(BusinessLogicException.class)
                .extracting("exceptionCode")
                .isEqualTo(ExceptionCode.INVALID_INPUT_VALUE);
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
