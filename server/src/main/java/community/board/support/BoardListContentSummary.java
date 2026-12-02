package community.board.support;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

public final class BoardListContentSummary {
    private static final int MAX_TEXT_LENGTH = 240;

    private BoardListContentSummary() {
    }

    public static String summarize(String html) {
        if (html == null || html.isBlank()) {
            return html;
        }

        Document source = Jsoup.parseBodyFragment(html);
        Element firstImage = source.selectFirst("img[src]");
        String text = source.text();
        if (text.length() > MAX_TEXT_LENGTH) {
            text = text.substring(0, MAX_TEXT_LENGTH) + "...";
        }

        Document output = Document.createShell("");
        output.outputSettings().prettyPrint(false);
        Element body = output.body();

        // 목록에서는 첫 이미지와 짧은 요약만 내려 CLOB payload와 클라이언트 렌더링 비용을 줄인다.
        if (firstImage != null) {
            Element image = body.appendElement("img");
            image.attr("src", firstImage.attr("src"));
            if (firstImage.hasAttr("alt")) {
                image.attr("alt", firstImage.attr("alt"));
            }
        }
        if (!text.isBlank()) {
            body.appendElement("p").text(text);
        }

        return body.html();
    }
}
