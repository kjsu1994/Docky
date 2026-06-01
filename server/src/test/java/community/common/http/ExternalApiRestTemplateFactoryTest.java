package community.common.http;

import org.junit.jupiter.api.Test;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class ExternalApiRestTemplateFactoryTest {

    @Test
    void createAppliesConnectAndReadTimeouts() {
        RestTemplate restTemplate = ExternalApiRestTemplateFactory.create(1234, 5678);

        assertThat(restTemplate.getRequestFactory()).isInstanceOf(SimpleClientHttpRequestFactory.class);
        SimpleClientHttpRequestFactory factory = (SimpleClientHttpRequestFactory) restTemplate.getRequestFactory();
        assertThat(ReflectionTestUtils.getField(factory, "connectTimeout")).isEqualTo(1234);
        assertThat(ReflectionTestUtils.getField(factory, "readTimeout")).isEqualTo(5678);
    }
}
