package community.member.support;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class ProfileUrlNormalizer {
    private static final int PROFILE_OBJECT_KEY_MAX_LENGTH = 512;

    private ProfileUrlNormalizer() {
    }

    public static String normalize(String profileUrl) {
        if (profileUrl == null || profileUrl.isBlank()) {
            return profileUrl;
        }

        if (profileUrl.startsWith("/api/image/view")) {
            return isValidProfileObjectKey(extractQueryParam(profileUrl, "path")) ? profileUrl : null;
        }

        if (profileUrl.startsWith("/upload-files/")) {
            return toProfileProxyUrl(profileUrl.replaceFirst("^/upload-files/", ""));
        }

        if (!(profileUrl.startsWith("http://") || profileUrl.startsWith("https://"))) {
            return profileUrl;
        }

        try {
            URI uri = URI.create(profileUrl);
            String path = uri.getPath();
            if (path == null || path.isBlank()) {
                return profileUrl;
            }

            if ("/api/image/view".equals(path)) {
                return isTrustedProfileStorageUrl(uri) && isValidProfileObjectKey(extractQueryParam(profileUrl, "path"))
                        ? toProfileProxyUrl(extractQueryParam(profileUrl, "path"))
                        : null;
            }

            if (!isTrustedProfileStorageUrl(uri)) {
                return profileUrl;
            }

            return toProfileProxyUrl(extractStorageObjectKey(path));
        } catch (Exception ignored) {
            return profileUrl;
        }
    }

    private static String extractStorageObjectKey(String rawPath) {
        String objectKey = rawPath.startsWith("/") ? rawPath.substring(1) : rawPath;
        if (objectKey.startsWith("upload-files/")) {
            return objectKey.substring("upload-files/".length());
        }
        int slashIndex = objectKey.indexOf('/');
        if (slashIndex > 0) {
            return objectKey.substring(slashIndex + 1);
        }
        return objectKey;
    }

    private static String toProfileProxyUrl(String objectKey) {
        if (!isValidProfileObjectKey(objectKey)) {
            return null;
        }
        return "/api/image/view?path=" + URLEncoder.encode(objectKey, StandardCharsets.UTF_8);
    }

    private static boolean isInternalStorageUrl(URI uri) {
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        return "localhost".equals(host)
                || "127.0.0.1".equals(host)
                || "minio".equals(host)
                || "host.docker.internal".equals(host)
                || uri.getPort() == 9000;
    }

    private static boolean isTrustedProfileStorageUrl(URI uri) {
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        return isInternalStorageUrl(uri)
                || "ctfmon.shop".equals(host)
                || "www.ctfmon.shop".equals(host);
    }

    private static boolean isValidProfileObjectKey(String objectKey) {
        if (objectKey == null) {
            return false;
        }
        String normalized = objectKey.trim();
        if (normalized.isBlank()
                || normalized.length() > PROFILE_OBJECT_KEY_MAX_LENGTH
                || !normalized.startsWith("profile/")
                || normalized.startsWith("/")
                || normalized.contains("..")
                || normalized.contains("\\")
                || normalized.contains("?")
                || normalized.contains("#")
                || normalized.chars().anyMatch(Character::isWhitespace)) {
            return false;
        }
        String lower = normalized.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jpg")
                || lower.endsWith(".jpeg")
                || lower.endsWith(".png")
                || lower.endsWith(".gif")
                || lower.endsWith(".webp")
                || lower.endsWith(".bmp");
    }

    private static String extractQueryParam(String rawUrl, String name) {
        try {
            URI uri = URI.create(rawUrl);
            String rawQuery = uri.getRawQuery();
            if (rawQuery == null || rawQuery.isBlank()) {
                return null;
            }
            for (String part : rawQuery.split("&")) {
                int separator = part.indexOf('=');
                String rawName = separator >= 0 ? part.substring(0, separator) : part;
                if (name.equals(URLDecoder.decode(rawName, StandardCharsets.UTF_8))) {
                    return separator >= 0
                            ? URLDecoder.decode(part.substring(separator + 1), StandardCharsets.UTF_8)
                            : "";
                }
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }
}
