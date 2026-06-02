package community.invest.service;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class DartFinancialStatementResponseReaderContractTest {

    @Test
    void dartFinancialAndDividendJsonUseBoundedResponseReader() throws Exception {
        String source = Files.readString(Path.of("src/main/java/community/invest/service/DartFinancialStatementService.java"));

        assertThat(source)
                .contains("ExternalApiResponseReader.getForUtf8")
                .contains("DART_JSON_MAX_BYTES")
                .contains("objectMapper.readValue")
                .doesNotContain("restTemplate.getForObject")
                .doesNotContain("ResponseEntity<String>");
    }
}
