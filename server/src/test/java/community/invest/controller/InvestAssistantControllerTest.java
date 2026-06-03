package community.invest.controller;

import community.exception.ExceptionController;
import community.invest.service.InvestAssistantService;
import community.invest.service.InvestAssistantV2Service;
import community.invest.service.InvestAssistantV3Service;
import community.invest.service.InvestChartService;
import community.invest.service.InvestPortfolioService;
import community.invest.service.InvestSymbolSearchService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InvestAssistantControllerTest {

    @Test
    void analysisRejectsOversizedSymbolBeforeServiceCall() throws Exception {
        Fixture fixture = fixture();

        fixture.mockMvc.perform(get("/invest/analysis")
                        .param("market", "US")
                        .param("symbol", "A".repeat(21)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"))
                .andExpect(jsonPath("$.message").value("종목코드는 20자 이하로 입력해주세요."));

        verifyNoInteractions(fixture.investAssistantService);
    }

    @Test
    void chartRejectsOversizedIntervalBeforeServiceCall() throws Exception {
        Fixture fixture = fixture();

        fixture.mockMvc.perform(get("/invest/chart")
                        .param("market", "KR")
                        .param("symbol", "005930")
                        .param("interval", "TOO_LONG_INTERVAL"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"))
                .andExpect(jsonPath("$.message").value("차트 주기는 10자 이하로 입력해주세요."));

        verifyNoInteractions(fixture.investChartService);
    }

    @Test
    void symbolSuggestRejectsOversizedQueryBeforeServiceCall() throws Exception {
        Fixture fixture = fixture();

        fixture.mockMvc.perform(get("/invest/symbols/suggest")
                        .param("market", "KR")
                        .param("query", "삼성".repeat(41)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT_VALUE"))
                .andExpect(jsonPath("$.message").value("검색어는 80자 이하로 입력해주세요."));

        verifyNoInteractions(fixture.investSymbolSearchService);
    }

    private Fixture fixture() {
        InvestAssistantService investAssistantService = mock(InvestAssistantService.class);
        InvestAssistantV2Service investAssistantV2Service = mock(InvestAssistantV2Service.class);
        InvestAssistantV3Service investAssistantV3Service = mock(InvestAssistantV3Service.class);
        InvestChartService investChartService = mock(InvestChartService.class);
        InvestSymbolSearchService investSymbolSearchService = mock(InvestSymbolSearchService.class);
        InvestPortfolioService investPortfolioService = mock(InvestPortfolioService.class);
        MockMvc mockMvc = MockMvcBuilders
                .standaloneSetup(new InvestAssistantController(
                        investAssistantService,
                        investAssistantV2Service,
                        investAssistantV3Service,
                        investChartService,
                        investSymbolSearchService,
                        investPortfolioService))
                .setControllerAdvice(new ExceptionController())
                .build();

        return new Fixture(mockMvc, investAssistantService, investChartService, investSymbolSearchService);
    }

    private static class Fixture {
        private final MockMvc mockMvc;
        private final InvestAssistantService investAssistantService;
        private final InvestChartService investChartService;
        private final InvestSymbolSearchService investSymbolSearchService;

        private Fixture(MockMvc mockMvc,
                        InvestAssistantService investAssistantService,
                        InvestChartService investChartService,
                        InvestSymbolSearchService investSymbolSearchService) {
            this.mockMvc = mockMvc;
            this.investAssistantService = investAssistantService;
            this.investChartService = investChartService;
            this.investSymbolSearchService = investSymbolSearchService;
        }
    }
}
