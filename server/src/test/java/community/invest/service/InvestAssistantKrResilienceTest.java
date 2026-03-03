package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import community.invest.dto.InvestAssistantV3Dto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InvestAssistantKrResilienceTest {

    @Test
    void krV1KeepsAnalysisWhenKisQuoteFails() {
        DartFinancialStatementService dartService = mock(DartFinancialStatementService.class);
        AlphaVantageInvestService alphaService = mock(AlphaVantageInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantService service = new InvestAssistantService(dartService, alphaService, kisService, opinionEngine);

        DartFinancialStatementService.DartAnalysisResult result = buildKrResult();
        when(dartService.getLatestAnnualSummary("006910")).thenReturn(result);
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.KR, "006910"))
                .thenThrow(new RuntimeException("provider down"));
        when(opinionEngine.buildOpinion(eq(InvestMarket.KR), any()))
                .thenReturn(InvestAssistantDto.Opinion.builder()
                        .signal("NEUTRAL")
                        .score(60)
                        .summary("기본 의견")
                        .positives(List.of())
                        .risks(List.of())
                        .build());

        InvestAssistantDto.AnalysisResponse response = service.analyze("KR", "006910");

        assertEquals("006910", response.getSymbol());
        assertNull(response.getPriceSnapshot());
        assertNotNull(response.getFinancialSummary());
        assertTrue(response.getLimitations().stream()
                .anyMatch(item -> item.contains("KR KIS quote issue")));
    }

    @Test
    void krV2KeepsAnalysisWhenKisQuoteFails() {
        DartFinancialStatementService dartService = mock(DartFinancialStatementService.class);
        AlphaVantageInvestService alphaService = mock(AlphaVantageInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        KrInvestNewsService newsService = mock(KrInvestNewsService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantV2Service service = new InvestAssistantV2Service(
                dartService, alphaService, kisService, newsService, opinionEngine);

        DartFinancialStatementService.DartAnalysisResult result = buildKrResult();
        when(dartService.getLatestAnnualSummary("006910")).thenReturn(result);
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.KR, "006910"))
                .thenThrow(new RuntimeException("provider down"));
        when(newsService.getNewsIssues("보성파워텍")).thenReturn(List.of());
        when(opinionEngine.buildOpinion(eq(InvestMarket.KR), any()))
                .thenReturn(InvestAssistantDto.Opinion.builder()
                        .signal("NEUTRAL")
                        .score(60)
                        .summary("기본 의견")
                        .positives(List.of())
                        .risks(List.of())
                        .build());

        InvestAssistantV2Dto.AnalysisResponse response = service.analyze("KR", "006910", List.of());

        assertEquals("006910", response.getSymbol());
        assertNull(response.getPriceSnapshot());
        assertNotNull(response.getFinancialSummary());
        assertTrue(response.getLimitations().stream()
                .anyMatch(item -> item.contains("KR KIS quote issue")));
    }

    private DartFinancialStatementService.DartAnalysisResult buildKrResult() {
        InvestAssistantDto.FinancialSummary summary = InvestAssistantDto.FinancialSummary.builder()
                .source("DART-OFS")
                .businessYear(2024)
                .revenue(BigDecimal.valueOf(1000))
                .operatingIncome(BigDecimal.valueOf(100))
                .netIncome(BigDecimal.valueOf(80))
                .totalAssets(BigDecimal.valueOf(2000))
                .totalLiabilities(BigDecimal.valueOf(900))
                .totalEquity(BigDecimal.valueOf(1100))
                .debtRatio(BigDecimal.valueOf(81.82))
                .currentRatio(BigDecimal.valueOf(150))
                .build();

        return new DartFinancialStatementService.DartAnalysisResult(
                "보성파워텍",
                summary,
                List.of(summary),
                null,
                List.<InvestAssistantV3Dto.KrQuarterlyEarningsPoint>of());
    }
}
