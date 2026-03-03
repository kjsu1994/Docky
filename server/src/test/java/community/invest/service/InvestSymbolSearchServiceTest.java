package community.invest.service;

import community.invest.dto.InvestAssistantDto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InvestSymbolSearchServiceTest {

    @Test
    void prefersKisDirectoryForUsTickerSearch() {
        KisDomesticSymbolDirectoryService krDirectory = mock(KisDomesticSymbolDirectoryService.class);
        KisOverseasSymbolDirectoryService kisDirectory = mock(KisOverseasSymbolDirectoryService.class);
        InvestSymbolSearchService service = new InvestSymbolSearchService(krDirectory, kisDirectory);

        when(kisDirectory.searchUs("HRZN", 5))
                .thenReturn(List.of(InvestAssistantDto.SymbolCandidate.builder()
                        .symbol("HRZN")
                        .companyName("HORIZON TECHNOLOGY FINANCE CORP")
                        .displayName("HORIZON TECHNOLOGY FINANCE CORP(HRZN)")
                        .exchange("NASDAQ")
                        .assetType("EQUITY")
                        .currency("USD")
                        .region("UNITED_STATES")
                        .matchScore(BigDecimal.ONE)
                        .build()));

        InvestAssistantDto.SymbolSuggestResponse response = service.suggest("US", "HRZN", 5);

        assertEquals(1, response.getItems().size());
        assertEquals("HORIZON TECHNOLOGY FINANCE CORP", response.getItems().get(0).getCompanyName());
        assertEquals("HORIZON TECHNOLOGY FINANCE CORP(HRZN)", response.getItems().get(0).getDisplayName());
    }

    @Test
    void usesKisDirectoryExactFallbackWhenDirectorySearchReturnsEmpty() {
        KisDomesticSymbolDirectoryService krDirectory = mock(KisDomesticSymbolDirectoryService.class);
        KisOverseasSymbolDirectoryService kisDirectory = mock(KisOverseasSymbolDirectoryService.class);
        InvestSymbolSearchService service = new InvestSymbolSearchService(krDirectory, kisDirectory);

        when(kisDirectory.searchUs("HRZN(HRZN)", 5)).thenReturn(List.of());
        when(kisDirectory.searchUs("HRZN", 5)).thenReturn(List.of());
        when(kisDirectory.findUsBySymbol("HRZN"))
                .thenReturn(Optional.of(InvestAssistantDto.SymbolCandidate.builder()
                        .symbol("HRZN")
                        .companyName("HORIZON TECHNOLOGY FINANCE CORP")
                        .displayName("HORIZON TECHNOLOGY FINANCE CORP(HRZN)")
                        .exchange("NASDAQ")
                        .assetType("EQUITY")
                        .currency("USD")
                        .region("UNITED_STATES")
                        .matchScore(BigDecimal.ONE)
                        .build()));

        InvestAssistantDto.SymbolSuggestResponse response = service.suggest("US", "HRZN(HRZN)", 5);

        assertEquals(1, response.getItems().size());
        assertEquals("HORIZON TECHNOLOGY FINANCE CORP(HRZN)", response.getItems().get(0).getDisplayName());
    }

    @Test
    void prefersKisDirectoryForKrCompanySearch() {
        KisDomesticSymbolDirectoryService krDirectory = mock(KisDomesticSymbolDirectoryService.class);
        KisOverseasSymbolDirectoryService usDirectory = mock(KisOverseasSymbolDirectoryService.class);
        InvestSymbolSearchService service = new InvestSymbolSearchService(krDirectory, usDirectory);

        when(krDirectory.search("삼성바이오로직스", 5))
                .thenReturn(List.of(InvestAssistantDto.SymbolCandidate.builder()
                        .symbol("207940")
                        .companyName("삼성바이오로직스")
                        .displayName("삼성바이오로직스(207940)")
                        .exchange("KOSPI")
                        .assetType("EQUITY")
                        .currency("KRW")
                        .region("KOREA")
                        .matchScore(BigDecimal.valueOf(0.95))
                        .build()));

        InvestAssistantDto.SymbolSuggestResponse response = service.suggest("KR", "삼성바이오로직스", 5);

        assertEquals(1, response.getItems().size());
        assertEquals("207940", response.getItems().get(0).getSymbol());
        assertEquals("삼성바이오로직스(207940)", response.getItems().get(0).getDisplayName());
    }
}
