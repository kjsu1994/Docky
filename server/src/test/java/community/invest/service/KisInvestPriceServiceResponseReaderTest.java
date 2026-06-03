package community.invest.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import community.exception.BusinessLogicException;
import community.invest.config.InvestProperties;
import community.invest.dto.InvestAssistantDto;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KisInvestPriceServiceResponseReaderTest {

    @Test
    void domesticPriceSnapshotUsesBoundedReaderPath() {
        KisInvestPriceService service = service();
        RestTemplate restTemplate = (RestTemplate) ReflectionTestUtils.getField(service, "restTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        server.expect(requestTo("http://kis.example.test/oauth2/tokenP"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"grant_type\":\"client_credentials\",\"appkey\":\"app-key\",\"appsecret\":\"app-secret\"}"))
                .andRespond(withSuccess("{\"access_token\":\"token-value\",\"expires_in\":\"3600\"}",
                        MediaType.APPLICATION_JSON));

        server.expect(requestTo("http://kis.example.test/uapi/domestic-stock/v1/quotations/inquire-price?FID_COND_MRKT_DIV_CODE=J&FID_INPUT_ISCD=005930"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("authorization", "Bearer token-value"))
                .andExpect(header("tr_id", "FHKST01010100"))
                .andRespond(withSuccess("{\"rt_cd\":\"0\",\"output\":{\"stck_bsop_date\":\"20260602\",\"stck_prpr\":\"70000\",\"prdy_vrss\":\"1000\",\"prdy_ctrt\":\"1.45\",\"stck_oprc\":\"69000\",\"stck_hgpr\":\"71000\",\"stck_lwpr\":\"68000\",\"stck_sdpr\":\"69000\",\"acml_vol\":\"12345\"}}",
                        MediaType.APPLICATION_JSON));

        InvestAssistantDto.PriceSnapshot snapshot = service.getPriceSnapshot(InvestMarket.KR, "005930");

        assertThat(snapshot.getSource()).isEqualTo("KIS");
        assertThat(snapshot.getPrice()).isEqualByComparingTo("70000");
        assertThat(snapshot.getAsOfDate()).isEqualTo("20260602");
        server.verify();
    }

    @Test
    void kisResponsesUseBoundedExternalApiReader() throws Exception {
        String source = Files.readString(Path.of("src/main/java/community/invest/service/KisInvestPriceService.java"));

        assertThat(source)
                .contains("ExternalApiResponseReader.getForUtf8")
                .contains("ExternalApiResponseReader.postJsonForUtf8")
                .contains("KIS_JSON_MAX_BYTES")
                .contains("KIS_TOKEN_MAX_BYTES")
                .doesNotContain("ResponseEntity<String>")
                .doesNotContain("String.class");
    }

    @Test
    void kisProviderErrorDoesNotExposeRawUpstreamMessage() {
        KisInvestPriceService service = service();
        RestTemplate restTemplate = (RestTemplate) ReflectionTestUtils.getField(service, "restTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        server.expect(requestTo("http://kis.example.test/oauth2/tokenP"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{\"access_token\":\"token-value\",\"expires_in\":\"3600\"}",
                        MediaType.APPLICATION_JSON));

        server.expect(requestTo("http://kis.example.test/uapi/domestic-stock/v1/quotations/inquire-price?FID_COND_MRKT_DIV_CODE=J&FID_INPUT_ISCD=005930"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"rt_cd\":\"1\",\"msg1\":\"upstream appsecret=leaked\"}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.getPriceSnapshot(InvestMarket.KR, "005930"))
                .isInstanceOf(BusinessLogicException.class)
                .hasMessageContaining("KIS API 오류가 발생했습니다. 잠시 후 다시 시도해주세요.")
                .hasMessageNotContaining("appsecret=leaked");

        server.verify();
    }

    private KisInvestPriceService service() {
        InvestProperties properties = new InvestProperties();
        properties.getKis().setEnabled(true);
        properties.getKis().setMock(true);
        properties.getKis().setMockBaseUrl("http://kis.example.test");
        properties.getKis().setAppKey("app-key");
        properties.getKis().setAppSecret("app-secret");
        return new KisInvestPriceService(properties, new ObjectMapper());
    }
}
