package community.invest.service;

import community.invest.dto.InvestAssistantV2Dto;
import community.naver.dto.SearchNewsDto;
import community.naver.service.NaverClient;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KrInvestNewsServiceTest {

    @Test
    void newsIssueUrlFallsBackToSafeNaverLinkWhenOriginalLinkIsUnsafe() {
        NaverClient naverClient = mock(NaverClient.class);
        KrInvestNewsService service = new KrInvestNewsService(naverClient);
        SearchNewsDto.Response.NewsItem item = new SearchNewsDto.Response.NewsItem(
                "<b>Acme</b>",
                "javascript:alert(1)",
                "https://news.example.test/article",
                "요약",
                "Tue, 02 Jun 2026 09:00:00 +0900"
        );
        when(naverClient.searchQuerySet("Acme", 1, 5, "date"))
                .thenReturn(new SearchNewsDto.Response(null, 1, 1, 5, List.of(item)));

        List<InvestAssistantV2Dto.NewsIssue> issues = service.getNewsIssues("Acme");

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).getTitle()).isEqualTo("Acme");
        assertThat(issues.get(0).getUrl()).isEqualTo("https://news.example.test/article");
    }

    @Test
    void newsIssueUrlIsNullWhenProviderLinksAreUnsafe() {
        NaverClient naverClient = mock(NaverClient.class);
        KrInvestNewsService service = new KrInvestNewsService(naverClient);
        SearchNewsDto.Response.NewsItem item = new SearchNewsDto.Response.NewsItem(
                "Acme",
                "data:text/html,<script>alert(1)</script>",
                "//evil.example.test/news",
                "요약",
                "Tue, 02 Jun 2026 09:00:00 +0900"
        );
        when(naverClient.searchQuerySet("Acme", 1, 5, "date"))
                .thenReturn(new SearchNewsDto.Response(null, 1, 1, 5, List.of(item)));

        List<InvestAssistantV2Dto.NewsIssue> issues = service.getNewsIssues("Acme");

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).getUrl()).isNull();
    }

    @Test
    void newsIssueUrlAcceptsDomainLikeFallbackAsHttps() {
        NaverClient naverClient = mock(NaverClient.class);
        KrInvestNewsService service = new KrInvestNewsService(naverClient);
        SearchNewsDto.Response.NewsItem item = new SearchNewsDto.Response.NewsItem(
                "Acme",
                "",
                "news.example.test/article?id=1",
                "요약",
                "Tue, 02 Jun 2026 09:00:00 +0900"
        );
        when(naverClient.searchQuerySet("Acme", 1, 5, "date"))
                .thenReturn(new SearchNewsDto.Response(null, 1, 1, 5, List.of(item)));

        List<InvestAssistantV2Dto.NewsIssue> issues = service.getNewsIssues("Acme");

        assertThat(issues).hasSize(1);
        assertThat(issues.get(0).getUrl()).isEqualTo("https://news.example.test/article?id=1");
    }
}
