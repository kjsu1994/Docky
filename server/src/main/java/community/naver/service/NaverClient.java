package community.naver.service;

import community.naver.dto.SearchNewsDto;
import community.common.http.ExternalApiRestTemplateFactory;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class NaverClient {
    private static final String DEFAULT_NEWS_QUERY = "기후위기";
    private static final String DEFAULT_SORT = "sim";
    private static final int DEFAULT_DISPLAY = 20;
    private static final int MAX_DISPLAY = 50;
    private static final int MAX_START = 1000;
    private static final long NEWS_CACHE_TTL_MILLIS = 60_000L;
    private static final int CONNECT_TIMEOUT_MS = 2_000;
    private static final int READ_TIMEOUT_MS = 5_000;

    @Value("${naver.openapi.client-id}")
    private String naverClientId;

    @Value("${naver.openapi.client-secret}")
    private String naverClientSecret;

    @Value("${naver.url.search.news}")
    private String naverNewSearchUrl;
    private final RestTemplate restTemplate = ExternalApiRestTemplateFactory.create(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS);
    private final Object newsCacheLock = new Object();
    private final Map<String, CachedValue<SearchNewsDto.Response>> newsCache = new ConcurrentHashMap<>();

    /**
     * 네이버 개발자 센터 오픈 API 방식 (뉴스 검색)
     */
    public SearchNewsDto.Response searchNews(SearchNewsDto.Post post){
        // 이중 인코딩 방지를 위해 URI 직접 생성
        URI uri = UriComponentsBuilder.fromHttpUrl(naverNewSearchUrl)
                .queryParam("query", post.getQuery())
                .queryParam("display", post.getDisplay())
                .queryParam("start", post.getStart())
                .queryParam("sort", post.getSort())
                .build()
                .encode()
                .toUri();

        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Naver-Client-Id", naverClientId);
        headers.set("X-Naver-Client-Secret", naverClientSecret);
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Void> httpEntity = new HttpEntity<>(headers);
        ParameterizedTypeReference<SearchNewsDto.Response> responseType = new ParameterizedTypeReference<>(){};

        try {
            log.info("Naver Open API Request URI: {}", uri);
            var responseEntity = restTemplate.exchange(
                    uri,
                    HttpMethod.GET,
                    httpEntity,
                    responseType
            );
            SearchNewsDto.Response response = responseEntity.getBody();
            if (response == null) {
                return new SearchNewsDto.Response(null, 0, post.getStart(), post.getDisplay(), Collections.emptyList());
            }
            if (response.getItems() == null) {
                response.setItems(Collections.emptyList());
            }
            return response;
        } catch (Exception e) {
            log.error("Naver Open API 호출 중 에러 발생: {}", e.getMessage());
            throw new BusinessLogicException(
                    ExceptionCode.UPSTREAM_API_ERROR,
                    "네이버 뉴스 조회에 실패했습니다. 잠시 후 다시 시도해주세요."
            );
        }
    }

    public SearchNewsDto.Response searchQuerySet(String query, int start, int display, String sort){
        SearchNewsDto.Post post = new SearchNewsDto.Post();
        post.setQuery(normalizeQuery(query));
        post.setStart(clamp(start, 1, MAX_START));
        post.setDisplay(clamp(display, 1, MAX_DISPLAY));
        post.setSort(normalizeSort(sort));
        String cacheKey = post.getQuery() + ":" + post.getStart() + ":" + post.getDisplay() + ":" + post.getSort();
        long now = System.currentTimeMillis();
        CachedValue<SearchNewsDto.Response> cached = newsCache.get(cacheKey);
        if (isFresh(cached, now)) {
            return cached.value;
        }

        synchronized (newsCacheLock) {
            cached = newsCache.get(cacheKey);
            if (isFresh(cached, now)) {
                return cached.value;
            }
            SearchNewsDto.Response response = searchNews(post);
            newsCache.put(cacheKey, new CachedValue<>(response, now + NEWS_CACHE_TTL_MILLIS));
            return response;
        }
    }

    private String normalizeQuery(String query) {
        String normalized = query == null ? "" : query.trim();
        return normalized.isEmpty() ? DEFAULT_NEWS_QUERY : normalized;
    }

    private String normalizeSort(String sort) {
        String normalized = sort == null ? "" : sort.trim().toLowerCase(Locale.ROOT);
        if ("date".equals(normalized)) {
            return "date";
        }
        return DEFAULT_SORT;
    }

    private int clamp(int value, int min, int max) {
        if (value < min) return min;
        return Math.min(value, max);
    }

    private boolean isFresh(CachedValue<?> cached, long now) {
        return cached != null && cached.expiresAtMillis > now;
    }

    private static class CachedValue<T> {
        private final T value;
        private final long expiresAtMillis;

        private CachedValue(T value, long expiresAtMillis) {
            this.value = value;
            this.expiresAtMillis = expiresAtMillis;
        }
    }
}
