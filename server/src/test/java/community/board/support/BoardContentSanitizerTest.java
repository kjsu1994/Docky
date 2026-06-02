package community.board.support;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BoardContentSanitizerTest {

    @Test
    void sanitizeRemovesScriptHandlersAndUnsafeLinks() {
        String sanitized = BoardContentSanitizer.sanitize(
                "<p onclick=\"alert(1)\">본문</p>" +
                        "<script>alert(1)</script>" +
                        "<a href=\"javascript:alert(1)\">위험 링크</a>" +
                        "<iframe srcdoc=\"<script>alert(1)</script>\"></iframe>"
        );

        assertThat(sanitized).contains("<p>본문</p>");
        assertThat(sanitized).contains(">위험 링크</a>");
        assertThat(sanitized)
                .doesNotContain("script")
                .doesNotContain("onclick")
                .doesNotContain("javascript:")
                .doesNotContain("iframe");
    }

    @Test
    void sanitizeKeepsSafeLinksAndImagesWithRuntimeGuards() {
        String sanitized = BoardContentSanitizer.sanitize(
                "<a href=\"https://ctfmon.shop/path\">링크</a>" +
                        "<img src=\"/api/image/view?path=editor%2Fimage.png\" onerror=\"alert(1)\" alt=\"사진\">"
        );

        assertThat(sanitized).contains("href=\"https://ctfmon.shop/path\"");
        assertThat(sanitized).contains("target=\"_blank\"");
        assertThat(sanitized).contains("rel=\"noopener noreferrer\"");
        assertThat(sanitized).contains("src=\"/api/image/view?path=editor%2Fimage.png\"");
        assertThat(sanitized).contains("loading=\"lazy\"");
        assertThat(sanitized).contains("decoding=\"async\"");
        assertThat(sanitized).doesNotContain("onerror");
    }

    @Test
    void sanitizeRemovesImagesOutsidePublicProxyPolicy() {
        String sanitized = BoardContentSanitizer.sanitize(
                "<img src=\"https://tracker.example/pixel.png\" alt=\"외부\">" +
                        "<img src=\"/api/image/view?path=boards%2F1%2Fimage.png\" alt=\"첨부\">" +
                        "<img src=\"/api/image/view?path=editor%2Fvector.svg\" alt=\"SVG\">" +
                        "<img src=\"/api/image/view?path=editor%2F..%2Fsecret.png\" alt=\"경로 우회\">" +
                        "<img src=\"/api/image/view?path=profile%2Favatar.webp\" width=\"100%\" height=\"80\" alt=\"프로필\">"
        );

        assertThat(sanitized)
                .doesNotContain("tracker.example")
                .doesNotContain("boards%2F")
                .doesNotContain("vector.svg")
                .doesNotContain("secret.png");
        assertThat(sanitized).contains("src=\"/api/image/view?path=profile%2Favatar.webp\"");
        assertThat(sanitized).doesNotContain("width=");
        assertThat(sanitized).contains("height=\"80\"");
    }
}
