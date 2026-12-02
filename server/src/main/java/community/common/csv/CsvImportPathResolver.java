package community.common.csv;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import org.springframework.util.StringUtils;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CsvImportPathResolver {
    private static final Path CONTAINER_CSV_ROOT = Path.of("/data/csv_data");
    private static final Path CONTAINER_CSV_UPLOAD_ROOT = Path.of("/data/streaming/csv_imports");
    private static final Path COMPOSE_HOST_CSV_ROOT = Path.of("C:/compose/minio-data/csv_data");
    private static final int CSV_PATH_MAX_LENGTH = 512;
    private static final String INVALID_CSV_PATH_MESSAGE = "CSV 파일은 /data/csv_data 또는 설정된 CSV 디렉터리 안의 .csv 파일만 사용할 수 있습니다.";

    private CsvImportPathResolver() {
    }

    public static Path resolveExistingCsv(String csvPath, String notFoundMessage, String... configuredCsvPaths) {
        Path requestedPath = parsePath(csvPath);
        requireCsvExtension(requestedPath);

        List<Path> allowedRoots = allowedRoots(configuredCsvPaths);
        Path existingPath = resolveExistingRequestedPath(requestedPath, allowedRoots);
        if (existingPath != null) {
            return existingPath;
        }

        Path fallbackPath = resolveFallbackPath(requestedPath, allowedRoots);
        if (fallbackPath != null) {
            return fallbackPath;
        }

        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, notFoundMessage);
    }

    private static Path parsePath(String csvPath) {
        if (!StringUtils.hasText(csvPath) || csvPath.trim().length() > CSV_PATH_MAX_LENGTH) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, INVALID_CSV_PATH_MESSAGE);
        }
        try {
            return Path.of(csvPath.trim());
        } catch (InvalidPathException ex) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, INVALID_CSV_PATH_MESSAGE);
        }
    }

    private static List<Path> allowedRoots(String... configuredCsvPaths) {
        List<Path> roots = new ArrayList<>();
        if (configuredCsvPaths != null) {
            for (String configuredCsvPath : configuredCsvPaths) {
                if (!StringUtils.hasText(configuredCsvPath)) {
                    continue;
                }
                try {
                    Path parent = Path.of(configuredCsvPath.trim()).toAbsolutePath().normalize().getParent();
                    if (parent != null) {
                        addIfAbsent(roots, normalizeRoot(parent));
                    }
                } catch (InvalidPathException ignored) {
                    // Invalid configured paths will fail later when used directly.
                }
            }
        }
        addIfAbsent(roots, normalizeAbsolute(CONTAINER_CSV_ROOT));
        addIfAbsent(roots, normalizeAbsolute(CONTAINER_CSV_UPLOAD_ROOT));
        addIfAbsent(roots, normalizeAbsolute(COMPOSE_HOST_CSV_ROOT));
        return roots;
    }

    private static Path resolveExistingRequestedPath(Path requestedPath, List<Path> allowedRoots) {
        if (!Files.exists(requestedPath)) {
            return null;
        }
        Path realPath = normalizeExisting(requestedPath);
        requireAllowed(realPath, allowedRoots);
        return realPath;
    }

    private static Path resolveFallbackPath(Path requestedPath, List<Path> allowedRoots) {
        Path composeFallback = resolveComposeHostFallback(requestedPath);
        if (composeFallback != null && Files.exists(composeFallback)) {
            Path realPath = normalizeExisting(composeFallback);
            requireAllowed(realPath, allowedRoots);
            return realPath;
        }

        if (requestedPath.getParent() == null && requestedPath.getFileName() != null) {
            for (Path allowedRoot : allowedRoots) {
                Path candidate = allowedRoot.resolve(requestedPath.getFileName()).normalize();
                if (Files.exists(candidate)) {
                    Path realPath = normalizeExisting(candidate);
                    requireAllowed(realPath, allowedRoots);
                    return realPath;
                }
            }
        }
        return null;
    }

    private static Path resolveComposeHostFallback(Path requestedPath) {
        String normalizedRequest = requestedPath.toString().replace('\\', '/');
        String composePrefix = "C:/compose/minio-data/csv_data/";
        if (normalizedRequest.startsWith(composePrefix)) {
            String relativeFile = normalizedRequest.substring(composePrefix.length());
            if (relativeFile.contains("..")) {
                return null;
            }
            return normalizeAbsolute(CONTAINER_CSV_ROOT.resolve(relativeFile));
        }

        Path absoluteRequested = normalizeAbsolute(requestedPath);
        Path hostRoot = normalizeAbsolute(COMPOSE_HOST_CSV_ROOT);
        if (!absoluteRequested.startsWith(hostRoot)) {
            return null;
        }

        Path relative = hostRoot.relativize(absoluteRequested);
        if (relative.toString().contains("..")) {
            return null;
        }
        return normalizeAbsolute(CONTAINER_CSV_ROOT.resolve(relative));
    }

    private static void requireCsvExtension(Path path) {
        Path fileName = path.getFileName();
        if (fileName == null || !fileName.toString().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, INVALID_CSV_PATH_MESSAGE);
        }
    }

    private static void requireAllowed(Path realPath, List<Path> allowedRoots) {
        for (Path allowedRoot : allowedRoots) {
            if (realPath.startsWith(allowedRoot)) {
                return;
            }
        }
        throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, INVALID_CSV_PATH_MESSAGE);
    }

    private static Path normalizeExisting(Path path) {
        try {
            return path.toRealPath();
        } catch (Exception ex) {
            return normalizeAbsolute(path);
        }
    }

    private static Path normalizeRoot(Path path) {
        if (Files.exists(path)) {
            try {
                return path.toRealPath();
            } catch (Exception ignored) {
            }
        }
        return normalizeAbsolute(path);
    }

    private static Path normalizeAbsolute(Path path) {
        return path.toAbsolutePath().normalize();
    }

    private static void addIfAbsent(List<Path> roots, Path root) {
        if (!roots.contains(root)) {
            roots.add(root);
        }
    }
}
