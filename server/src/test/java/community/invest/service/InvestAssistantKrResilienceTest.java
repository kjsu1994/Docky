package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import community.invest.dto.InvestAssistantV3Dto;
import community.invest.dto.InvestChartDto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InvestAssistantKrResilienceTest {

    @Test
    void krV1KeepsAnalysisWhenKisQuoteFails() {
        DartFinancialStatementService dartService = mock(DartFinancialStatementService.class);
        SecEdgarInvestService secService = mock(SecEdgarInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        KisDomesticSymbolDirectoryService directoryService = mock(KisDomesticSymbolDirectoryService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantService service = new InvestAssistantService(
                dartService, secService, kisService, directoryService, opinionEngine);

        DartFinancialStatementService.DartAnalysisResult result = buildKrResult();
        when(directoryService.findBySymbol("006910")).thenReturn(Optional.empty());
        when(dartService.getLatestAnnualSummary("006910")).thenReturn(result);
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.KR, "006910"))
                .thenThrow(new RuntimeException("provider down"));
        when(opinionEngine.buildOpinion(eq(InvestMarket.KR), any()))
                .thenReturn(buildOpinion("NEUTRAL", "기본 분석"));

        InvestAssistantDto.AnalysisResponse response = service.analyze("KR", "006910");

        assertEquals("006910", response.getSymbol());
        assertNull(response.getPriceSnapshot());
        assertNotNull(response.getFinancialSummary());
        assertTrue(response.getLimitations().stream()
                .anyMatch(item -> item.contains("국내 KIS 현재가 이슈")));
    }

    @Test
    void krV2KeepsAnalysisWhenKisQuoteFails() {
        DartFinancialStatementService dartService = mock(DartFinancialStatementService.class);
        SecEdgarInvestService secService = mock(SecEdgarInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        KisDomesticSymbolDirectoryService directoryService = mock(KisDomesticSymbolDirectoryService.class);
        KrInvestNewsService newsService = mock(KrInvestNewsService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantV2Service service = new InvestAssistantV2Service(
                dartService, secService, kisService, directoryService, newsService, opinionEngine);

        DartFinancialStatementService.DartAnalysisResult result = buildKrResult();
        when(directoryService.findBySymbol("006910")).thenReturn(Optional.empty());
        when(dartService.getLatestAnnualSummary("006910")).thenReturn(result);
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.KR, "006910"))
                .thenThrow(new RuntimeException("provider down"));
        when(newsService.getNewsIssues("보성파워텍")).thenReturn(List.of());
        when(opinionEngine.buildOpinion(eq(InvestMarket.KR), any()))
                .thenReturn(buildOpinion("NEUTRAL", "기본 분석"));

        InvestAssistantV2Dto.AnalysisResponse response = service.analyze("KR", "006910");

        assertEquals("006910", response.getSymbol());
        assertNull(response.getPriceSnapshot());
        assertNotNull(response.getFinancialSummary());
        assertTrue(response.getLimitations().stream()
                .anyMatch(item -> item.contains("국내 KIS 현재가 이슈")));
    }

    @Test
    void krV1KeepsKnownEquityQuoteWhenDartProviderFails() {
        DartFinancialStatementService dartService = mock(DartFinancialStatementService.class);
        SecEdgarInvestService secService = mock(SecEdgarInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        KisDomesticSymbolDirectoryService directoryService = mock(KisDomesticSymbolDirectoryService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantService service = new InvestAssistantService(
                dartService, secService, kisService, directoryService, opinionEngine);

        when(directoryService.findBySymbol("005930")).thenReturn(Optional.of(buildKrEquityCandidate()));
        when(dartService.getLatestAnnualSummary("005930"))
                .thenThrow(new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR, "DART provider down"));
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.KR, "005930")).thenReturn(buildPriceSnapshot());
        when(opinionEngine.buildOpinion(eq(InvestMarket.KR), isNull()))
                .thenReturn(buildOpinion("INSUFFICIENT_DATA", "DART unavailable"));

        InvestAssistantDto.AnalysisResponse response = service.analyze("KR", "005930");

        assertEquals("005930", response.getSymbol());
        assertEquals("SAMSUNG ELECTRONICS", response.getCompanyName());
        assertNotNull(response.getPriceSnapshot());
        assertNull(response.getFinancialSummary());
        assertTrue(response.getLimitations().stream().anyMatch(item -> item.contains("DART")));
    }

    @Test
    void krV2KeepsKnownEquityQuoteWhenDartProviderFails() {
        DartFinancialStatementService dartService = mock(DartFinancialStatementService.class);
        SecEdgarInvestService secService = mock(SecEdgarInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        KisDomesticSymbolDirectoryService directoryService = mock(KisDomesticSymbolDirectoryService.class);
        KrInvestNewsService newsService = mock(KrInvestNewsService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantV2Service service = new InvestAssistantV2Service(
                dartService, secService, kisService, directoryService, newsService, opinionEngine);

        when(directoryService.findBySymbol("005930")).thenReturn(Optional.of(buildKrEquityCandidate()));
        when(dartService.getLatestAnnualSummary("005930"))
                .thenThrow(new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR, "DART provider down"));
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.KR, "005930")).thenReturn(buildPriceSnapshot());
        when(opinionEngine.buildOpinion(eq(InvestMarket.KR), isNull()))
                .thenReturn(buildOpinion("INSUFFICIENT_DATA", "DART unavailable"));

        InvestAssistantV2Dto.AnalysisResponse response = service.analyze("KR", "005930");

        assertEquals("005930", response.getSymbol());
        assertEquals("SAMSUNG ELECTRONICS", response.getCompanyName());
        assertNotNull(response.getPriceSnapshot());
        assertNull(response.getFinancialSummary());
        assertTrue(response.getNewsIssues().isEmpty());
        assertTrue(response.getLimitations().stream().anyMatch(item -> item.contains("DART")));
    }

    @Test
    void krV3KeepsKnownEquityQuoteWhenDartProviderFails() {
        DartFinancialStatementService dartService = mock(DartFinancialStatementService.class);
        SecEdgarInvestService secService = mock(SecEdgarInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        KisDomesticSymbolDirectoryService directoryService = mock(KisDomesticSymbolDirectoryService.class);
        KrInvestNewsService newsService = mock(KrInvestNewsService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantV3Service service = new InvestAssistantV3Service(
                dartService, secService, kisService, directoryService, newsService, opinionEngine);

        when(directoryService.findBySymbol("005930")).thenReturn(Optional.of(buildKrEquityCandidate()));
        when(dartService.getLatestAnnualSummary("005930"))
                .thenThrow(new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR, "DART provider down"));
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.KR, "005930")).thenReturn(buildPriceSnapshot());
        when(kisService.getDomesticDailyCandles(eq("005930"), any())).thenReturn(List.of());
        when(opinionEngine.buildRecommendation(eq(InvestMarket.KR), isNull(), any(), any(), eq(List.of()), any(), isNull(), isNull(), isNull(), isNull()))
                .thenReturn(buildRecommendation());

        InvestAssistantV3Dto.AnalysisResponse response = service.analyze("KR", "005930");

        assertEquals("005930", response.getSymbol());
        assertEquals("SAMSUNG ELECTRONICS", response.getCompanyName());
        assertNotNull(response.getPriceSnapshot());
        assertNull(response.getFinancialSummary());
        assertTrue(response.getAvailableSections().contains("price_snapshot"));
        assertTrue(response.getLimitations().stream().anyMatch(item -> item.contains("DART")));
    }

    @Test
    void krV1KeepsEtfQuoteWhenDartSummaryIsMissing() {
        DartFinancialStatementService dartService = mock(DartFinancialStatementService.class);
        SecEdgarInvestService secService = mock(SecEdgarInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        KisDomesticSymbolDirectoryService directoryService = mock(KisDomesticSymbolDirectoryService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantService service = new InvestAssistantService(
                dartService, secService, kisService, directoryService, opinionEngine);

        when(directoryService.findBySymbol("480020")).thenReturn(Optional.of(buildKrEtfCandidate()));
        when(dartService.getLatestAnnualSummary("480020"))
                .thenThrow(new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                        "DART 연간 재무제표를 찾을 수 없습니다. 종목코드: 480020"));
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.KR, "480020")).thenReturn(buildPriceSnapshot());
        when(opinionEngine.buildOpinion(eq(InvestMarket.KR), isNull()))
                .thenReturn(buildOpinion("INSUFFICIENT_DATA", "ETF 재무 정보 부족"));

        InvestAssistantDto.AnalysisResponse response = service.analyze("KR", "480020");

        assertEquals("480020", response.getSymbol());
        assertEquals("ACE 미국빅테크7+데일리타겟커버드콜(합성)", response.getCompanyName());
        assertNotNull(response.getPriceSnapshot());
        assertNull(response.getFinancialSummary());
        assertTrue(response.getLimitations().stream()
                .anyMatch(item -> item.contains("국내 ETF 보완 경로가 활성화되었습니다")));
        assertTrue(response.getLimitations().stream()
                .anyMatch(item -> item.contains("국내 ETF 프로필은 KIS 종목 디렉터리와 현재가 데이터만 사용합니다.")));
    }

    @Test
    void krV2KeepsEtfQuoteWhenDartSummaryIsMissing() {
        DartFinancialStatementService dartService = mock(DartFinancialStatementService.class);
        SecEdgarInvestService secService = mock(SecEdgarInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        KisDomesticSymbolDirectoryService directoryService = mock(KisDomesticSymbolDirectoryService.class);
        KrInvestNewsService newsService = mock(KrInvestNewsService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantV2Service service = new InvestAssistantV2Service(
                dartService, secService, kisService, directoryService, newsService, opinionEngine);

        when(directoryService.findBySymbol("480020")).thenReturn(Optional.of(buildKrEtfCandidate()));
        when(dartService.getLatestAnnualSummary("480020"))
                .thenThrow(new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                        "DART 연간 재무제표를 찾을 수 없습니다. 종목코드: 480020"));
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.KR, "480020")).thenReturn(buildPriceSnapshot());
        when(opinionEngine.buildOpinion(eq(InvestMarket.KR), isNull()))
                .thenReturn(buildOpinion("INSUFFICIENT_DATA", "ETF 재무 정보 부족"));

        InvestAssistantV2Dto.AnalysisResponse response = service.analyze("KR", "480020");

        assertEquals("480020", response.getSymbol());
        assertEquals("ACE 미국빅테크7+데일리타겟커버드콜(합성)", response.getCompanyName());
        assertNotNull(response.getPriceSnapshot());
        assertNull(response.getFinancialSummary());
        assertNotNull(response.getOverview());
        assertEquals("ETF", response.getOverview().getSector());
        assertTrue(response.getNewsIssues().isEmpty());
        assertTrue(response.getLimitations().stream()
                .anyMatch(item -> item.contains("국내 ETF 개요/현재가 보완 경로가 활성화되었습니다")));
    }

    @Test
    void krV3KeepsEtfAnalysisWhenDartSummaryIsMissing() {
        DartFinancialStatementService dartService = mock(DartFinancialStatementService.class);
        SecEdgarInvestService secService = mock(SecEdgarInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        KisDomesticSymbolDirectoryService directoryService = mock(KisDomesticSymbolDirectoryService.class);
        KrInvestNewsService newsService = mock(KrInvestNewsService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantV3Service service = new InvestAssistantV3Service(
                dartService, secService, kisService, directoryService, newsService, opinionEngine);

        when(directoryService.findBySymbol("480020")).thenReturn(Optional.of(buildKrEtfCandidate()));
        when(dartService.getLatestAnnualSummary("480020"))
                .thenThrow(new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                        "DART 연간 재무제표를 찾을 수 없습니다. 종목코드: 480020"));
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.KR, "480020")).thenReturn(buildPriceSnapshot());
        when(opinionEngine.buildRecommendation(eq(InvestMarket.KR), isNull(), any(), any(), eq(List.of()), any(), isNull(), isNull(), isNull(), isNull()))
                .thenReturn(buildRecommendation());

        InvestAssistantV3Dto.AnalysisResponse response = service.analyze("KR", "480020");

        assertEquals("480020", response.getSymbol());
        assertEquals("ACE 미국빅테크7+데일리타겟커버드콜(합성)", response.getCompanyName());
        assertNotNull(response.getPriceSnapshot());
        assertNull(response.getFinancialSummary());
        assertNotNull(response.getOverview());
        assertNotNull(response.getEtfProfile());
        assertTrue(response.getNewsIssues().isEmpty());
        assertEquals(List.of("price_snapshot"), response.getAvailableSections());
        assertFalse(response.getLimitations().isEmpty());
        assertTrue(response.getLimitations().stream()
                .anyMatch(item -> item.contains("국내 ETF 프로필은 KIS 종목 디렉터리와 현재가 데이터")));
    }

    @Test
    void krV3IncludesTechnicalIndicatorsWhenDomesticDailyCandlesExist() {
        DartFinancialStatementService dartService = mock(DartFinancialStatementService.class);
        SecEdgarInvestService secService = mock(SecEdgarInvestService.class);
        KisInvestPriceService kisService = mock(KisInvestPriceService.class);
        KisDomesticSymbolDirectoryService directoryService = mock(KisDomesticSymbolDirectoryService.class);
        KrInvestNewsService newsService = mock(KrInvestNewsService.class);
        InvestOpinionEngine opinionEngine = mock(InvestOpinionEngine.class);
        InvestAssistantV3Service service = new InvestAssistantV3Service(
                dartService, secService, kisService, directoryService, newsService, opinionEngine);

        when(directoryService.findBySymbol("005930")).thenReturn(Optional.empty());
        when(dartService.getLatestAnnualSummary("005930")).thenReturn(buildKrResult());
        when(kisService.isConfigured()).thenReturn(true);
        when(kisService.getPriceSnapshot(InvestMarket.KR, "005930")).thenReturn(buildPriceSnapshot());
        when(kisService.getDomesticDailyCandles(eq("005930"), any())).thenReturn(buildDailyCandles());
        when(newsService.getNewsIssues("보성파워텍")).thenReturn(List.of());
        when(opinionEngine.buildRecommendation(eq(InvestMarket.KR), any(), any(), any(), eq(List.of()), any(), any(), any(), any(), any()))
                .thenReturn(buildRecommendation());

        InvestAssistantV3Dto.AnalysisResponse response = service.analyze("KR", "005930");

        assertNotNull(response.getTechnicalIndicators());
        assertNotNull(response.getTechnicalIndicators().getSma20());
        assertNotNull(response.getTechnicalIndicators().getRsi14());
        assertNotNull(response.getPriceRiskSnapshot());
        assertNotNull(response.getRiskAdjustedReturnSnapshot());
        assertNotNull(response.getStrategyBacktestSnapshot());
        assertNotNull(response.getScenarioStressSnapshot());
        assertTrue(response.getAvailableSections().contains("technical_indicators"));
        assertTrue(response.getAvailableSections().contains("price_risk"));
        assertTrue(response.getAvailableSections().contains("risk_adjusted_return"));
        assertTrue(response.getAvailableSections().contains("strategy_backtest"));
        assertTrue(response.getAvailableSections().contains("scenario_stress"));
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
                .debtRatio(new BigDecimal("81.82"))
                .currentRatio(BigDecimal.valueOf(150))
                .build();

        return new DartFinancialStatementService.DartAnalysisResult(
                "보성파워텍",
                summary,
                List.of(summary),
                null,
                List.of());
    }

    private InvestAssistantDto.SymbolCandidate buildKrEtfCandidate() {
        return InvestAssistantDto.SymbolCandidate.builder()
                .symbol("480020")
                .companyName("ACE 미국빅테크7+데일리타겟커버드콜(합성)")
                .displayName("ACE 미국빅테크7+데일리타겟커버드콜(합성)(480020)")
                .exchange("KRX")
                .currency("KRW")
                .assetType("ETF")
                .matchScore(BigDecimal.valueOf(99))
                .build();
    }

    private InvestAssistantDto.SymbolCandidate buildKrEquityCandidate() {
        return InvestAssistantDto.SymbolCandidate.builder()
                .symbol("005930")
                .companyName("SAMSUNG ELECTRONICS")
                .displayName("SAMSUNG ELECTRONICS(005930)")
                .exchange("KOSPI")
                .currency("KRW")
                .assetType("EQUITY")
                .matchScore(BigDecimal.ONE)
                .build();
    }

    private InvestAssistantDto.PriceSnapshot buildPriceSnapshot() {
        return InvestAssistantDto.PriceSnapshot.builder()
                .source("KIS")
                .price(BigDecimal.valueOf(10000))
                .changePercent(new BigDecimal("1.25"))
                .build();
    }

    private InvestAssistantDto.Opinion buildOpinion(String signal, String summary) {
        return InvestAssistantDto.Opinion.builder()
                .signal(signal)
                .score(55)
                .summary(summary)
                .positives(List.of())
                .risks(List.of())
                .build();
    }

    private InvestAssistantV3Dto.Recommendation buildRecommendation() {
        return InvestAssistantV3Dto.Recommendation.builder()
                .buyPercent(35)
                .neutralPercent(50)
                .sellPercent(15)
                .confidence(55)
                .signal("HOLD")
                .summary("ETF fallback recommendation")
                .reasons(List.of())
                .risks(List.of())
                .factors(List.of())
                .build();
    }

    private List<InvestChartDto.CandlePoint> buildDailyCandles() {
        List<InvestChartDto.CandlePoint> candles = new ArrayList<>();
        LocalDate start = LocalDate.of(2025, 1, 2);
        for (int index = 0; index < 250; index++) {
            candles.add(InvestChartDto.CandlePoint.builder()
                    .tradingDate(start.plusDays(index).toString())
                    .open(BigDecimal.valueOf(60_000L + index))
                    .high(BigDecimal.valueOf(60_500L + index))
                    .low(BigDecimal.valueOf(59_500L + index))
                    .close(BigDecimal.valueOf(60_000L + index))
                    .volume(BigDecimal.valueOf(1_000_000L + index))
                    .build());
        }
        return candles;
    }
}
