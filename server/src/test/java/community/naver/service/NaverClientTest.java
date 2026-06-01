package community.naver.service;

import community.naver.dto.SearchNewsDto;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NaverClientTest {

    @Test
    void searchQuerySetUsesShortCacheForSameNormalizedRequest() {
        CountingNaverClient client = new CountingNaverClient();

        SearchNewsDto.Response first = client.searchQuerySet(" 기후위기 ", 1, 20, "sim");
        SearchNewsDto.Response second = client.searchQuerySet("기후위기", 1, 20, "sim");

        assertThat(second).isSameAs(first);
        assertThat(client.calls).isEqualTo(1);
        assertThat(client.posts).hasSize(1);
        assertThat(client.posts.get(0).getQuery()).isEqualTo("기후위기");
    }

    @Test
    void searchQuerySetNormalizesInvalidParamsBeforeExternalCall() {
        CountingNaverClient client = new CountingNaverClient();

        SearchNewsDto.Response response = client.searchQuerySet("   ", 0, 999, "unknown");

        assertThat(response.getItems()).hasSize(1);
        assertThat(client.calls).isEqualTo(1);
        SearchNewsDto.Post post = client.posts.get(0);
        assertThat(post.getQuery()).isEqualTo("기후위기");
        assertThat(post.getStart()).isEqualTo(1);
        assertThat(post.getDisplay()).isEqualTo(50);
        assertThat(post.getSort()).isEqualTo("sim");
    }

    private static class CountingNaverClient extends NaverClient {
        private int calls;
        private final List<SearchNewsDto.Post> posts = new ArrayList<>();

        @Override
        public SearchNewsDto.Response searchNews(SearchNewsDto.Post post) {
            calls += 1;
            posts.add(post);
            SearchNewsDto.Response.NewsItem item = new SearchNewsDto.Response.NewsItem(
                    "<b>기후위기</b>",
                    "https://example.com/original",
                    "https://example.com/news",
                    "설명",
                    "Mon, 01 Jun 2026 10:00:00 +0900"
            );
            return new SearchNewsDto.Response(null, 1, post.getStart(), post.getDisplay(), List.of(item));
        }
    }
}
