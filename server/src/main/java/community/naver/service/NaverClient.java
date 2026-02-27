package community.naver.service;

import community.naver.dto.SearchNewsDto;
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

@Slf4j
@Service
@RequiredArgsConstructor
public class NaverClient {

    @Value("${naver.openapi.client-id}")
    private String naverClientId;

    @Value("${naver.openapi.client-secret}")
    private String naverClientSecret;

    @Value("${naver.url.search.news}")
    private String naverNewSearchUrl;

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
            var responseEntity = new RestTemplate().exchange(
                    uri,
                    HttpMethod.GET,
                    httpEntity,
                    responseType
            );
            return responseEntity.getBody();
        } catch (Exception e) {
            log.error("Naver Open API 호출 중 에러 발생: {}", e.getMessage());
            // 에러 발생 시 상세 내용을 확인하기 위해 예외를 던지거나 빈 객체 반환
            throw new RuntimeException("네이버 API 호출 실패: " + e.getMessage());
        }
    }

    public SearchNewsDto.Response searchQuerySet(String query, int start, int display, String sort){
        SearchNewsDto.Post post = new SearchNewsDto.Post();
        post.setQuery(query);
        post.setStart(start);
        post.setDisplay(display);
        post.setSort(sort);

        return searchNews(post);
    }
}
