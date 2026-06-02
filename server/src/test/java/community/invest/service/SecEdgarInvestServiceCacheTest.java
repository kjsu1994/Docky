package community.invest.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.invest.config.InvestProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SecEdgarInvestServiceCacheTest {

    @Test
    void cachesUsCompanyProfileForRepeatedSymbolRequests() {
        InvestProperties properties = new InvestProperties();
        SecEdgarInvestService service = new SecEdgarInvestService(
                properties,
                new ObjectMapper(),
                mock(KisInvestPriceService.class));
        RestTemplate restTemplate = (RestTemplate) ReflectionTestUtils.getField(service, "restTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        String cik = "0000320193";
        String tickersUrl = properties.getUs().getSec().getTickersUrl();
        String submissionsUrl = properties.getUs().getSec().getDataBaseUrl() + "/submissions/CIK" + cik + ".json";
        String factsUrl = properties.getUs().getSec().getDataBaseUrl() + "/api/xbrl/companyfacts/CIK" + cik + ".json";

        server.expect(requestTo(tickersUrl))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"0\":{\"cik_str\":320193,\"ticker\":\"AAPL\",\"title\":\"Apple Inc.\"}}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(submissionsUrl))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"name\":\"Apple Inc.\",\"exchanges\":[\"Nasdaq\"],\"sicDescription\":\"Consumer electronics\"}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo(factsUrl))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"facts\":{\"us-gaap\":{},\"dei\":{}}}", MediaType.APPLICATION_JSON));

        SecEdgarInvestService.UsProfilePayload first = service.getCompanyProfile("AAPL");
        SecEdgarInvestService.UsProfilePayload second = service.getCompanyProfile("aapl");

        assertThat(second).isSameAs(first);
        assertThat(second.getCompanyName()).isEqualTo("Apple Inc.");
        server.verify();
    }
}
