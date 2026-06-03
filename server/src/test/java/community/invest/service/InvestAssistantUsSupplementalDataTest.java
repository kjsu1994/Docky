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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InvestAssistantUsSupplementalDataTest {

    @Test
    void usV3KeepsQuoteAndSurfacesSecProviderIssue() {
        SecEdgarInvestService secService = mock(SecEdgarInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        KisDomesticSymbolDirectoryService directoryService = mock(KisDomesticSymbolDirectoryService.class);
        KrInvestNewsService newsService = mock(KrInvestNewsService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantV3Service service = new InvestAssistantV3Service(
                null, secService, kisService, directoryService, newsService, opinionEngine);

        BusinessLogicException providerFailure = new BusinessLogicException(
                ExceptionCode.UPSTREAM_API_ERROR,
                "SEC EDGAR 요청에 실패했습니다. appsecret=leaked");

        when(secService.getCompanyProfile("AAPL")).thenThrow(providerFailure);
        when(secService.getTechnicalIndicators("AAPL")).thenReturn(InvestAssistantV2Dto.TechnicalIndicators.builder().build());
        when(secService.enrichFinancialSummary(null, null)).thenReturn(null);
        when(secService.enrichDividendSnapshot(null, null)).thenReturn(null);
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.US, "AAPL")).thenReturn(InvestAssistantDto.PriceSnapshot.builder()
                .source("KIS")
                .asOfDate("2026-03-04")
                .price(BigDecimal.valueOf(180))
                .changePercent(BigDecimal.valueOf(1.2))
                .build());
        when(opinionEngine.buildRecommendation(eq(InvestMarket.US), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(InvestAssistantV3Dto.Recommendation.builder()
                        .signal("NEUTRAL")
                        .confidence(40)
                        .buyPercent(30)
                        .neutralPercent(40)
                        .sellPercent(30)
                        .summary("quote only")
                        .reasons(List.of())
                        .risks(List.of())
                        .factors(List.of())
                        .build());

        InvestAssistantV3Dto.AnalysisResponse response = service.analyze("US", "AAPL");

        assertEquals(0, BigDecimal.valueOf(180).compareTo(response.getPriceSnapshot().getPrice()));
        assertEquals("AAPL", response.getCompanyName());
        assertTrue(response.getLimitations().stream()
                .anyMatch(item -> item.contains("미국 SEC 재무/개요 제공자 이슈: 제공자 응답을 현재 사용할 수 없습니다.")));
        assertFalse(response.getLimitations().stream()
                .anyMatch(item -> item.contains("appsecret=leaked")));
    }

    @Test
    void usV3ExposesDividendSnapshotAndExpandedFinancialSummary() {
        SecEdgarInvestService secService = mock(SecEdgarInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        KisDomesticSymbolDirectoryService directoryService = mock(KisDomesticSymbolDirectoryService.class);
        KrInvestNewsService newsService = mock(KrInvestNewsService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantV3Service service = new InvestAssistantV3Service(
                null, secService, kisService, directoryService, newsService, opinionEngine);

        SecEdgarInvestService.UsProfilePayload profile = SecEdgarInvestService.UsProfilePayload.builder()
                .symbol("MSFT")
                .companyName("Microsoft")
                .overview(InvestAssistantV2Dto.AssetOverview.builder()
                        .source("SEC_EDGAR")
                        .exchange("NASDAQ")
                        .currency("USD")
                        .industry("Software")
                        .description("SEC filing profile")
                        .build())
                .build();

        InvestAssistantDto.PriceSnapshot kisSnapshot = InvestAssistantDto.PriceSnapshot.builder()
                .source("KIS")
                .asOfDate("2026-03-04")
                .price(BigDecimal.valueOf(100))
                .changePercent(BigDecimal.valueOf(1.5))
                .build();

        InvestAssistantV3Dto.DividendSnapshot dividendSnapshot = InvestAssistantV3Dto.DividendSnapshot.builder()
                .dividendPerShare(BigDecimal.valueOf(3))
                .dividendYield(BigDecimal.valueOf(3))
                .dividendGrowthRate(BigDecimal.valueOf(7.5))
                .dividendPayoutRatio(BigDecimal.valueOf(35))
                .dividendLabel("배당 안정 구간")
                .history(List.of(
                        InvestAssistantV3Dto.DividendHistoryPoint.builder()
                                .businessYear(2025)
                                .dividendPerShare(BigDecimal.valueOf(2.8))
                                .reportedDividendYield(null)
                                .build()))
                .build();

        InvestAssistantDto.FinancialSummary expandedSummary = InvestAssistantDto.FinancialSummary.builder()
                .source("SEC_EDGAR")
                .businessYear(2025)
                .revenue(BigDecimal.valueOf(1200))
                .operatingIncome(BigDecimal.valueOf(300))
                .netIncome(BigDecimal.valueOf(250))
                .totalAssets(BigDecimal.valueOf(5000))
                .totalLiabilities(BigDecimal.valueOf(2100))
                .totalEquity(BigDecimal.valueOf(2900))
                .currentAssets(BigDecimal.valueOf(1500))
                .currentLiabilities(BigDecimal.valueOf(900))
                .debtRatio(BigDecimal.valueOf(72.4138))
                .currentRatio(BigDecimal.valueOf(166.6667))
                .revenueGrowthRate(BigDecimal.valueOf(8))
                .operatingIncomeGrowthRate(BigDecimal.valueOf(10))
                .netIncomeGrowthRate(BigDecimal.valueOf(12))
                .currency("USD")
                .marketCap(BigDecimal.valueOf(1000000))
                .per(BigDecimal.valueOf(22))
                .eps(BigDecimal.valueOf(5))
                .profitMargin(BigDecimal.valueOf(18))
                .returnOnEquity(BigDecimal.valueOf(24))
                .dividendPerShare(BigDecimal.valueOf(3))
                .dividendYield(BigDecimal.valueOf(3))
                .dividendGrowthRate(BigDecimal.valueOf(7.5))
                .dividendPayoutRatio(BigDecimal.valueOf(35))
                .build();

        when(secService.getCompanyProfile("MSFT")).thenReturn(profile);
        when(secService.getTechnicalIndicators("MSFT")).thenReturn(InvestAssistantV2Dto.TechnicalIndicators.builder().build());
        when(secService.enrichFinancialSummary(profile, kisSnapshot)).thenReturn(expandedSummary);
        when(secService.enrichDividendSnapshot(profile, kisSnapshot)).thenReturn(dividendSnapshot);
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.US, "MSFT")).thenReturn(kisSnapshot);
        when(opinionEngine.buildRecommendation(eq(InvestMarket.US), any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(InvestAssistantV3Dto.Recommendation.builder()
                        .signal("BUY")
                        .confidence(80)
                        .buyPercent(60)
                        .neutralPercent(25)
                        .sellPercent(15)
                        .summary("test recommendation")
                        .reasons(List.of())
                        .risks(List.of())
                        .factors(List.of())
                        .build());

        InvestAssistantV3Dto.AnalysisResponse response = service.analyze("US", "MSFT");

        assertNotNull(response.getDividendSnapshot());
        assertTrue(response.getAvailableSections().contains("dividend_snapshot"));
        assertEquals(0, BigDecimal.valueOf(3).compareTo(response.getDividendSnapshot().getDividendYield()));
        assertEquals(0, BigDecimal.valueOf(1200).compareTo(response.getFinancialSummary().getRevenue()));
        assertEquals(0, BigDecimal.valueOf(3).compareTo(response.getFinancialSummary().getDividendPerShare()));
    }
}
