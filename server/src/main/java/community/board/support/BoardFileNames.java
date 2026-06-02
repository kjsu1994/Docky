package community.board.support;

import java.util.UUID;

public final class BoardFileNames {
    private static final String BOARD_ATTACHMENT_PREFIX = "boards/";
    private static final int MAX_SAFE_NAME_LENGTH = 120;
    private static final int MAX_EXTENSION_LENGTH = 20;
    private static final int MAX_OBJECT_KEY_LENGTH = 512;

    private BoardFileNames() {
    }

    public static String buildBoardObjectKey(Long boardId, String originalName) {
        String boardSegment = boardId == null ? "unknown" : String.valueOf(boardId);
        return BOARD_ATTACHMENT_PREFIX + boardSegment + "/" + UUID.randomUUID() + "/" + sanitizeOriginalName(originalName);
    }

    public static String toDisplayName(String storedFileName) {
        if (storedFileName == null || storedFileName.isBlank()) {
            return "attachment";
        }
        if (storedFileName.startsWith(BOARD_ATTACHMENT_PREFIX)) {
            int lastSlash = storedFileName.lastIndexOf('/');
            if (lastSlash >= 0 && lastSlash < storedFileName.length() - 1) {
                return storedFileName.substring(lastSlash + 1);
            }
        }
        return storedFileName;
    }

    public static boolean isValidBoardObjectKey(Long boardId, String storedFileName) {
        if (boardId == null || boardId <= 0 || storedFileName == null || storedFileName.isBlank()) {
            return false;
        }
        String expectedPrefix = BOARD_ATTACHMENT_PREFIX + boardId + "/";
        return storedFileName.length() <= MAX_OBJECT_KEY_LENGTH
                && storedFileName.startsWith(expectedPrefix)
                && !storedFileName.contains("..")
                && !storedFileName.contains("\\")
                && !storedFileName.contains("?")
                && !storedFileName.contains("#")
                && storedFileName.chars().noneMatch(Character::isWhitespace);
    }

    private static String sanitizeOriginalName(String originalName) {
        if (originalName == null || originalName.isBlank()) {
            return "attachment";
        }

        String normalized = originalName.replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String baseName = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        String safeName = baseName
                .replaceAll("\\p{Cntrl}+", "_")
                .replaceAll("[\\\\/:*?\"<>|#%&+]", "_")
                .replaceAll("\\s+", "_")
                .trim();

        if (safeName.isBlank() || ".".equals(safeName) || "..".equals(safeName)) {
            return "attachment";
        }
        return truncatePreservingExtension(safeName);
    }

    private static String truncatePreservingExtension(String fileName) {
        if (fileName.length() <= MAX_SAFE_NAME_LENGTH) {
            return fileName;
        }

        int dotIndex = fileName.lastIndexOf('.');
        int extensionLength = fileName.length() - dotIndex;
        if (dotIndex > 0 && extensionLength > 0 && extensionLength <= MAX_EXTENSION_LENGTH) {
            int baseLength = MAX_SAFE_NAME_LENGTH - extensionLength;
            return fileName.substring(0, Math.max(1, baseLength)) + fileName.substring(dotIndex);
        }
        return fileName.substring(0, MAX_SAFE_NAME_LENGTH);
    }
}
