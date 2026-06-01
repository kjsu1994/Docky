package community.board.support;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.safety.Safelist;

public final class BoardContentSanitizer {
    private static final String SAFE_BASE_URI = "https://ctfmon.shop/";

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
        return Jsoup.clean(html, SAFE_BASE_URI, BOARD_CONTENT_SAFELIST, OUTPUT_SETTINGS);
    }
}
