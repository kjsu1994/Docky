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
        DartCompanyDirectoryService dart = mock(DartCompanyDirectoryService.class);
        KisOverseasSymbolDirectoryService kisDirectory = mock(KisOverseasSymbolDirectoryService.class);
        InvestSymbolSearchService service = new InvestSymbolSearchService(dart, kisDirectory);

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
        DartCompanyDirectoryService dart = mock(DartCompanyDirectoryService.class);
        KisOverseasSymbolDirectoryService kisDirectory = mock(KisOverseasSymbolDirectoryService.class);
        InvestSymbolSearchService service = new InvestSymbolSearchService(dart, kisDirectory);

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
}
