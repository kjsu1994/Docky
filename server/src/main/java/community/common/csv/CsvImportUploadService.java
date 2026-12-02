package community.common.csv;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

@Service
public class CsvImportUploadService {
    private static final Path DEFAULT_CSV_ROOT = Path.of("/data/csv_data");
    private static final Path FALLBACK_CSV_UPLOAD_ROOT = Path.of("/data/streaming/csv_imports");
    private static final DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    public Path saveUploadedCsv(MultipartFile file, String category, String configuredCsvPath) {
        validateCsvFile(file);
        String safeCategory = sanitizePathSegment(category, "facility");
        String fileName = buildStoredFileName(file.getOriginalFilename());

        Path primaryDir = resolveCsvRoot(configuredCsvPath)
                .resolve("imports")
                .resolve(safeCategory)
                .normalize()
                .toAbsolutePath();
        try {
            return saveToDirectory(file, primaryDir, fileName);
        } catch (IOException primaryFailure) {
            Path fallbackDir = FALLBACK_CSV_UPLOAD_ROOT
                    .resolve(safeCategory)
                    .normalize()
                    .toAbsolutePath();
            try {
                return saveToDirectory(file, fallbackDir, fileName);
            } catch (IOException fallbackFailure) {
                throw new BusinessLogicException(ExceptionCode.INTERNAL_SERVER_ERROR, "failed to save uploaded CSV file.");
            }
        }
    }

    private Path saveToDirectory(MultipartFile file, Path importDir, String fileName) throws IOException {
        Path targetPath = importDir.resolve(fileName).normalize().toAbsolutePath();
        if (!targetPath.startsWith(importDir)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "invalid CSV upload path.");
        }
        try {
            Files.createDirectories(importDir);
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }
            return targetPath;
        } catch (IOException e) {
            throw e;
        }
    }

    private void validateCsvFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "CSV file is required.");
        }
        String originalName = file.getOriginalFilename();
        if (!StringUtils.hasText(originalName) || !originalName.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "only .csv files can be imported.");
        }
    }

    private Path resolveCsvRoot(String configuredCsvPath) {
        if (StringUtils.hasText(configuredCsvPath)) {
            try {
                Path parent = Path.of(configuredCsvPath.trim()).toAbsolutePath().normalize().getParent();
                if (parent != null) {
                    return parent;
                }
            } catch (InvalidPathException ignored) {
                // Fall back to the standard in-cluster CSV root.
            }
        }
        return DEFAULT_CSV_ROOT.toAbsolutePath().normalize();
    }

    private String buildStoredFileName(String originalName) {
        String baseName = StringUtils.hasText(originalName) ? Path.of(originalName).getFileName().toString() : "upload.csv";
        if (baseName.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            baseName = baseName.substring(0, baseName.length() - 4);
        }
        String safeBaseName = sanitizePathSegment(baseName, "dataset");
        return FILE_TIMESTAMP.format(LocalDateTime.now())
                + "-"
                + UUID.randomUUID()
                + "-"
                + safeBaseName
                + ".csv";
    }

    private String sanitizePathSegment(String value, String fallback) {
        String sanitized = String.valueOf(value == null ? "" : value)
                .trim()
                .replaceAll("[^A-Za-z0-9._-]+", "-")
                .replaceAll("-{2,}", "-")
                .replaceAll("(^[-.]+|[-.]+$)", "");
        if (!StringUtils.hasText(sanitized)) {
            return fallback;
        }
        return sanitized.length() > 80 ? sanitized.substring(0, 80) : sanitized;
    }
}
