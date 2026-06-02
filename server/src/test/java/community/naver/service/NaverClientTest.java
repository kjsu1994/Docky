package community.naver.service;

import community.naver.dto.SearchNewsDto;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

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

    @Test
    void searchQuerySetLimitsQueryLengthBeforeExternalCall() {
        CountingNaverClient client = new CountingNaverClient();
        StringBuilder longQuery = new StringBuilder();
        for (int i = 0; i < 90; i++) {
            longQuery.append('A');
        }

        client.searchQuerySet(longQuery.toString(), 1, 20, "sim");

        assertThat(client.posts).hasSize(1);
        assertThat(client.posts.get(0).getQuery()).hasSize(60);
    }

    @Test
    void searchQuerySetBoundsCacheGrowthAndKeepsNewestRequestCached() {
        CountingNaverClient client = new CountingNaverClient();

        for (int index = 0; index < 130; index++) {
            client.searchQuerySet("topic-" + index, 1, 20, "sim");
        }

        int callsAfterFill = client.calls;
        client.searchQuerySet("topic-129", 1, 20, "sim");
        assertThat(client.calls).isEqualTo(callsAfterFill);

        client.searchQuerySet("topic-0", 1, 20, "sim");
        assertThat(client.calls).isEqualTo(callsAfterFill + 1);
    }

    @Test
    void searchNewsReadsProviderResponseThroughBoundedReader() {
        NaverClient client = new NaverClient();
        ReflectionTestUtils.setField(client, "naverClientId", "client-id");
        ReflectionTestUtils.setField(client, "naverClientSecret", "client-secret");
        ReflectionTestUtils.setField(client, "naverNewSearchUrl", "https://openapi.naver.test/v1/search/news.json");
        RestTemplate restTemplate = (RestTemplate) ReflectionTestUtils.getField(client, "restTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        server.expect(requestTo("https://openapi.naver.test/v1/search/news.json?query=climate&display=1&start=1&sort=sim"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Naver-Client-Id", "client-id"))
                .andExpect(header("X-Naver-Client-Secret", "client-secret"))
                .andRespond(withSuccess("{\"lastBuildDate\":\"Tue, 02 Jun 2026 10:00:00 +0900\",\"total\":1,\"start\":1,\"display\":1,\"items\":[{\"title\":\"Climate\",\"originallink\":\"https://example.com/original\",\"link\":\"https://example.com/news\",\"description\":\"News summary\",\"pubDate\":\"Tue, 02 Jun 2026 09:00:00 +0900\"}]}",
                        MediaType.APPLICATION_JSON));

        SearchNewsDto.Response response = client.searchNews(new SearchNewsDto.Post("climate", 1, 1, "sim"));

        assertThat(response.getItems()).hasSize(1);
        assertThat(response.getItems().get(0).getTitle()).isEqualTo("Climate");
        server.verify();
    }

    @Test
    void searchNewsUsesBoundedExternalApiReaderContract() throws Exception {
        String source = Files.readString(Path.of("src/main/java/community/naver/service/NaverClient.java"));

        assertThat(source)
                .contains("ExternalApiResponseReader.getForUtf8")
                .contains("NAVER_NEWS_JSON_MAX_BYTES")
                .doesNotContain("ParameterizedTypeReference")
                .doesNotContain("restTemplate.exchange");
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
