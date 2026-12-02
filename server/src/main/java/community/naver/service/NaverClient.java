package community.naver.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.common.http.ExternalApiResponseReader;
import community.naver.dto.SearchNewsDto;
import community.common.http.ExternalApiRestTemplateFactory;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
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
    private static final int MAX_QUERY_LENGTH = 60;
    private static final int MAX_DISPLAY = 50;
    private static final int MAX_START = 1000;
    private static final long NEWS_CACHE_TTL_MILLIS = 60_000L;
    private static final long NEWS_CACHE_TRIM_INTERVAL_MILLIS = 60_000L;
    private static final int NEWS_CACHE_MAX_SIZE = 128;
    private static final int CONNECT_TIMEOUT_MS = 2_000;
    private static final int READ_TIMEOUT_MS = 5_000;
    private static final int NAVER_NEWS_JSON_MAX_BYTES = 1 * 1024 * 1024;

    @Value("${naver.openapi.client-id}")
    private String naverClientId;

    @Value("${naver.openapi.client-secret}")
    private String naverClientSecret;

    @Value("${naver.url.search.news}")
    private String naverNewSearchUrl;
    private final RestTemplate restTemplate = ExternalApiRestTemplateFactory.create(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Object newsCacheLock = new Object();
    private final Map<String, CachedValue<SearchNewsDto.Response>> newsCache = new ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicLong newsCacheSequence = new java.util.concurrent.atomic.AtomicLong();
    private volatile long lastNewsCacheTrimAtMillis;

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

        try {
            if (log.isDebugEnabled()) {
                log.debug(
                        "Naver news request prepared. queryLength={}, display={}, start={}, sort={}",
                        post.getQuery() == null ? 0 : post.getQuery().length(),
                        post.getDisplay(),
                        post.getStart(),
                        post.getSort()
                );
            }
            String body = ExternalApiResponseReader.getForUtf8(
                    restTemplate,
                    uri,
                    headers,
                    NAVER_NEWS_JSON_MAX_BYTES
            );
            if (body == null || body.trim().isEmpty()) {
                return new SearchNewsDto.Response(null, 0, post.getStart(), post.getDisplay(), Collections.emptyList());
            }
            SearchNewsDto.Response response = objectMapper.readValue(body, SearchNewsDto.Response.class);
            if (response.getItems() == null) {
                response.setItems(Collections.emptyList());
            }
            return response;
        } catch (Exception e) {
            log.error("Naver news request failed. errorType={}", e.getClass().getSimpleName(), e);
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
        pruneNewsCacheIfNeeded(now);
        CachedValue<SearchNewsDto.Response> cached = newsCache.get(cacheKey);
        if (isFresh(cached, now)) {
            return cached.value;
        }

        // 서로 다른 검색어의 외부 HTTP 호출이 단일 synchronized 락에 직렬화되지 않도록 락 바깥에서 호출한다.
        SearchNewsDto.Response response = searchNews(post);
        long completedAt = System.currentTimeMillis();
        ensureNewsCacheCapacity(completedAt);
        newsCache.put(cacheKey, new CachedValue<>(response, completedAt + NEWS_CACHE_TTL_MILLIS, newsCacheSequence.incrementAndGet()));
        return response;
    }

    private String normalizeQuery(String query) {
        String normalized = query == null ? "" : query.trim();
        if (normalized.isEmpty()) {
            return DEFAULT_NEWS_QUERY;
        }
        return normalized.length() > MAX_QUERY_LENGTH ? normalized.substring(0, MAX_QUERY_LENGTH) : normalized;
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

    private void pruneNewsCacheIfNeeded(long now) {
        boolean timeToTrim = now - lastNewsCacheTrimAtMillis >= NEWS_CACHE_TRIM_INTERVAL_MILLIS;
        if (!timeToTrim && newsCache.size() <= NEWS_CACHE_MAX_SIZE) {
            return;
        }
        lastNewsCacheTrimAtMillis = now;
        newsCache.entrySet().removeIf(entry -> !isFresh(entry.getValue(), now));
        evictExcessNewsCacheEntries();
    }

    private void ensureNewsCacheCapacity(long now) {
        if (newsCache.size() < NEWS_CACHE_MAX_SIZE) {
            return;
        }
        newsCache.entrySet().removeIf(entry -> !isFresh(entry.getValue(), now));
        evictExcessNewsCacheEntries();
        lastNewsCacheTrimAtMillis = now;
    }

    private void evictExcessNewsCacheEntries() {
        // 상한 초과 시 전체 clear() 대신 가장 오래된 상위 25%만 선별 제거해 캐시 스탬피드를 줄인다.
        int overflow = newsCache.size() - NEWS_CACHE_MAX_SIZE + 1;
        if (overflow <= 0) {
            return;
        }
        int targetRemove = Math.max(overflow, NEWS_CACHE_MAX_SIZE / 4);
        newsCache.entrySet().stream()
                .sorted(java.util.Comparator
                        .comparingLong((Map.Entry<String, CachedValue<SearchNewsDto.Response>> e) -> e.getValue().expiresAtMillis)
                        .thenComparingLong(e -> e.getValue().sequence))
                .limit(targetRemove)
                .map(Map.Entry::getKey)
                .forEach(newsCache::remove);
    }

    private static class CachedValue<T> {
        private final T value;
        private final long expiresAtMillis;
        private final long sequence;

        private CachedValue(T value, long expiresAtMillis, long sequence) {
            this.value = value;
            this.expiresAtMillis = expiresAtMillis;
            this.sequence = sequence;
        }
    }
}
