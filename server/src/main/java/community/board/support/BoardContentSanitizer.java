package community.board.support;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Safelist;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class BoardContentSanitizer {
    private static final String SAFE_BASE_URI = "https://ctfmon.shop/";
    private static final int IMAGE_OBJECT_KEY_MAX_LENGTH = 512;
    private static final List<String> PUBLIC_IMAGE_PREFIXES = List.of("editor/", "profile/");
    private static final List<String> PUBLIC_IMAGE_HOSTS = List.of("ctfmon.shop", "www.ctfmon.shop");
    private static final List<String> RASTER_IMAGE_EXTENSIONS = List.of(
            ".jpg", ".jpeg", ".png", ".gif", ".webp", ".bmp"
    );
    private static final Pattern IMAGE_DIMENSION_VALUE = Pattern.compile("\\d{1,4}");

    private static final Safelist BOARD_CONTENT_SAFELIST = new Safelist()
            .addTags(
                    "a", "b", "blockquote", "br", "code", "div", "em",
                    "h1", "h2", "h3", "h4", "hr", "i", "img", "li",
                    "ol", "p", "pre", "s", "span", "strong", "u", "ul"
            )
            .addAttributes("a", "href", "title")
            .addAttributes("img", "src", "alt", "width", "height", "loading", "decoding")
            .addAttributes(":all", "title")
            .addProtocols("a", "href", "http", "https", "mailto")
            .addProtocols("img", "src", "http", "https")
            .addEnforcedAttribute("a", "target", "_blank")
            .addEnforcedAttribute("a", "rel", "noopener noreferrer")
            .addEnforcedAttribute("img", "loading", "lazy")
            .addEnforcedAttribute("img", "decoding", "async")
            .preserveRelativeLinks(true);

    private static final Document.OutputSettings OUTPUT_SETTINGS = new Document.OutputSettings()
            .prettyPrint(false);

    private BoardContentSanitizer() {
    }

    public static String sanitize(String html) {
        if (html == null) {
            return null;
        }
        String cleanedHtml = Jsoup.clean(html, SAFE_BASE_URI, BOARD_CONTENT_SAFELIST, OUTPUT_SETTINGS);
        Document document = Jsoup.parseBodyFragment(cleanedHtml, SAFE_BASE_URI);
        document.outputSettings(OUTPUT_SETTINGS);
        document.select("img").forEach(BoardContentSanitizer::enforceImagePolicy);
        return document.body().html();
    }

    private static void enforceImagePolicy(Element image) {
        if (!isAllowedPublicProxyImageSrc(image.attr("src"))) {
            image.remove();
            return;
        }
        removeUnsafeDimension(image, "width");
        removeUnsafeDimension(image, "height");
    }

    private static boolean isAllowedPublicProxyImageSrc(String rawSrc) {
        String src = rawSrc == null ? "" : rawSrc.trim();
        if (src.isBlank() || src.length() > 1024) {
            return false;
        }

        URI uri;
        try {
            uri = URI.create(src);
        } catch (IllegalArgumentException e) {
            return false;
        }

        if (uri.isAbsolute() && !isAllowedImageHost(uri)) {
            return false;
        }
        if (!"/api/image/view".equals(uri.getRawPath())) {
            return false;
        }

        String objectKey = extractQueryParam(uri.getRawQuery(), "path");
        return isAllowedPublicImageObjectKey(objectKey);
    }

    private static boolean isAllowedImageHost(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"https".equals(scheme) && !"http".equals(scheme)) {
            return false;
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        return PUBLIC_IMAGE_HOSTS.contains(host);
    }

    private static String extractQueryParam(String rawQuery, String name) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return null;
        }
        for (String part : rawQuery.split("&")) {
            int separator = part.indexOf('=');
            String rawName = separator >= 0 ? part.substring(0, separator) : part;
            if (name.equals(urlDecode(rawName))) {
                return separator >= 0 ? urlDecode(part.substring(separator + 1)) : "";
            }
        }
        return null;
    }

    private static String urlDecode(String rawValue) {
        try {
            return URLDecoder.decode(rawValue, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean isAllowedPublicImageObjectKey(String objectKey) {
        if (objectKey == null) {
            return false;
        }
        String normalized = objectKey.trim();
        if (normalized.isBlank()
                || normalized.length() > IMAGE_OBJECT_KEY_MAX_LENGTH
                || normalized.startsWith("/")
                || normalized.contains("..")
                || normalized.contains("\\")
                || normalized.contains("?")
                || normalized.contains("#")
                || normalized.chars().anyMatch(Character::isWhitespace)) {
            return false;
        }

        boolean allowedPrefix = PUBLIC_IMAGE_PREFIXES.stream().anyMatch(normalized::startsWith);
        if (!allowedPrefix) {
            return false;
        }

        String lower = normalized.toLowerCase(Locale.ROOT);
        return RASTER_IMAGE_EXTENSIONS.stream().anyMatch(lower::endsWith);
    }

    private static void removeUnsafeDimension(Element image, String attributeName) {
        String value = image.attr(attributeName);
        if (!value.isBlank() && !IMAGE_DIMENSION_VALUE.matcher(value).matches()) {
            image.removeAttr(attributeName);
        }
    }
}
