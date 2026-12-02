package community.common.http;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ExternalApiResponseReaderTest {

    @Test
    void getForUtf8RejectsResponseWhenContentLengthExceedsLimit() {
        RestTemplate restTemplate = ExternalApiRestTemplateFactory.create(100, 100);
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo("https://api.example.test/large"))
                .andRespond(withSuccess("123456789", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> ExternalApiResponseReader.getForUtf8(
                restTemplate,
                "https://api.example.test/large",
                null,
                8))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("External API response body exceeds 8 bytes");

        server.verify();
    }

    @Test
    void postJsonForUtf8WritesJsonAndRejectsOversizedResponse() {
        RestTemplate restTemplate = ExternalApiRestTemplateFactory.create(100, 100);
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        server.expect(requestTo("https://api.example.test/chat"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"message\":\"hi\"}"))
                .andRespond(withSuccess("123456789", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> ExternalApiResponseReader.postJsonForUtf8(
                restTemplate,
                "https://api.example.test/chat",
                headers,
                "{\"message\":\"hi\"}",
                8))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("External API response body exceeds 8 bytes");

        server.verify();
    }

    @Test
    void getForBytesReadsBinaryResponseWithinLimit() {
        RestTemplate restTemplate = ExternalApiRestTemplateFactory.create(100, 100);
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        server.expect(requestTo("https://api.example.test/file.zip"))
                .andRespond(withSuccess(new byte[]{1, 2, 3}, MediaType.APPLICATION_OCTET_STREAM));

        byte[] bytes = ExternalApiResponseReader.getForBytes(
                restTemplate,
                "https://api.example.test/file.zip",
                null,
                8);

        assertThat(bytes).containsExactly((byte) 1, (byte) 2, (byte) 3);
        server.verify();
    }
}
