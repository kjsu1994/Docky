package community.invest.service;

import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import community.invest.dto.InvestAssistantV3Dto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InvestOpinionEngineTest {

    private final InvestOpinionEngine engine = new InvestOpinionEngine();

    @Test
    void buildsPositiveOpinionForHealthyFinancials() {
        InvestAssistantDto.FinancialSummary summary = InvestAssistantDto.FinancialSummary.builder()
                .revenue(BigDecimal.valueOf(1000))
                .operatingIncome(BigDecimal.valueOf(200))
                .netIncome(BigDecimal.valueOf(150))
                .profitMargin(BigDecimal.valueOf(15))
                .totalEquity(BigDecimal.valueOf(800))
                .debtRatio(BigDecimal.valueOf(80))
                .currentRatio(BigDecimal.valueOf(180))
                .revenueGrowthRate(BigDecimal.valueOf(12))
                .operatingIncomeGrowthRate(BigDecimal.valueOf(11))
                .netIncomeGrowthRate(BigDecimal.valueOf(9))
                .dividendPerShare(BigDecimal.valueOf(1446))
                .dividendYield(BigDecimal.valueOf(3.2))
                .dividendGrowthRate(BigDecimal.valueOf(5.5))
                .build();

        InvestAssistantDto.Opinion opinion = engine.buildOpinion(InvestMarket.KR, summary);

        assertEquals("POSITIVE", opinion.getSignal());
        assertTrue(opinion.getScore() < 100);
        assertTrue(opinion.getScore() >= 70);
    }

    @Test
    void buildsCautionOpinionForWeakFinancials() {
        InvestAssistantDto.FinancialSummary summary = InvestAssistantDto.FinancialSummary.builder()
                .revenue(BigDecimal.valueOf(1000))
                .operatingIncome(BigDecimal.valueOf(-50))
                .netIncome(BigDecimal.valueOf(-80))
                .profitMargin(BigDecimal.valueOf(-7))
                .totalEquity(BigDecimal.valueOf(-10))
                .debtRatio(BigDecimal.valueOf(320))
                .currentRatio(BigDecimal.valueOf(50))
                .revenueGrowthRate(BigDecimal.valueOf(-8))
                .operatingIncomeGrowthRate(BigDecimal.valueOf(-12))
                .netIncomeGrowthRate(BigDecimal.valueOf(-15))
                .dividendYield(BigDecimal.valueOf(0.8))
                .dividendGrowthRate(BigDecimal.valueOf(-15))
                .dividendPayoutRatio(BigDecimal.valueOf(82))
                .build();

        InvestAssistantDto.Opinion opinion = engine.buildOpinion(InvestMarket.KR, summary);

        assertEquals("CAUTION", opinion.getSignal());
        assertTrue(opinion.getScore() <= 40);
    }

    @Test
    void differentiatesScoresBetweenTwoHealthyKrLargeCaps() {
        InvestAssistantDto.FinancialSummary samsungLike = InvestAssistantDto.FinancialSummary.builder()
                .operatingIncome(BigDecimal.valueOf(320))
                .netIncome(BigDecimal.valueOf(260))
                .profitMargin(BigDecimal.valueOf(18))
                .totalEquity(BigDecimal.valueOf(900))
                .debtRatio(BigDecimal.valueOf(42))
                .currentRatio(BigDecimal.valueOf(210))
                .revenueGrowthRate(BigDecimal.valueOf(8))
                .operatingIncomeGrowthRate(BigDecimal.valueOf(12))
                .netIncomeGrowthRate(BigDecimal.valueOf(10))
                .dividendYield(BigDecimal.valueOf(2.6))
                .dividendGrowthRate(BigDecimal.valueOf(4))
                .dividendPayoutRatio(BigDecimal.valueOf(28))
                .build();
        InvestAssistantDto.FinancialSummary naverLike = InvestAssistantDto.FinancialSummary.builder()
                .operatingIncome(BigDecimal.valueOf(180))
                .netIncome(BigDecimal.valueOf(140))
                .profitMargin(BigDecimal.valueOf(11))
                .totalEquity(BigDecimal.valueOf(700))
                .debtRatio(BigDecimal.valueOf(88))
                .currentRatio(BigDecimal.valueOf(145))
                .revenueGrowthRate(BigDecimal.valueOf(4))
                .operatingIncomeGrowthRate(BigDecimal.valueOf(6))
                .netIncomeGrowthRate(BigDecimal.valueOf(3))
                .dividendYield(BigDecimal.valueOf(0.7))
                .dividendGrowthRate(BigDecimal.ZERO)
                .dividendPayoutRatio(BigDecimal.valueOf(12))
                .build();

        InvestAssistantDto.Opinion samsungOpinion = engine.buildOpinion(InvestMarket.KR, samsungLike);
        InvestAssistantDto.Opinion naverOpinion = engine.buildOpinion(InvestMarket.KR, naverLike);

        assertNotEquals(samsungOpinion.getScore(), naverOpinion.getScore());
        assertTrue(samsungOpinion.getScore() > naverOpinion.getScore());
    }

    @Test
    void buildsKrOpinionEvenWhenSomeFinancialRatiosAreMissing() {
        InvestAssistantDto.FinancialSummary sparse = InvestAssistantDto.FinancialSummary.builder()
                .revenue(BigDecimal.valueOf(1200))
                .operatingIncome(BigDecimal.valueOf(80))
                .netIncome(BigDecimal.valueOf(55))
                .totalEquity(BigDecimal.valueOf(2400))
                .build();

        InvestAssistantDto.Opinion opinion = engine.buildOpinion(InvestMarket.KR, sparse);

        assertNotNull(opinion);
        assertNotNull(opinion.getScore());
        assertTrue(opinion.getScore() > 0);
    }

    @Test
    void keepsPositiveTiltRecommendationWhenSignalsAreBroadlyPositive() {
        InvestAssistantDto.FinancialSummary summary = InvestAssistantDto.FinancialSummary.builder()
                .profitMargin(BigDecimal.valueOf(22))
                .returnOnEquity(BigDecimal.valueOf(18))
                .ebitda(BigDecimal.valueOf(400))
                .revenueGrowthRate(BigDecimal.valueOf(14))
                .per(BigDecimal.valueOf(24))
                .build();
        InvestAssistantDto.PriceSnapshot priceSnapshot = InvestAssistantDto.PriceSnapshot.builder()
                .price(BigDecimal.valueOf(110))
                .changePercent(new BigDecimal("4.2"))
                .build();
        InvestAssistantV2Dto.TechnicalIndicators indicators = InvestAssistantV2Dto.TechnicalIndicators.builder()
                .sma20(BigDecimal.valueOf(105))
                .sma50(BigDecimal.valueOf(100))
                .rsi14(BigDecimal.valueOf(55))
                .macdHistogram(new BigDecimal("1.4"))
                .build();
        List<InvestAssistantV2Dto.NewsIssue> newsIssues = List.of(
                InvestAssistantV2Dto.NewsIssue.builder()
                        .title("Positive demand update")
                        .sentimentScore(new BigDecimal("0.32"))
                        .build(),
                InvestAssistantV2Dto.NewsIssue.builder()
                        .title("Margin improvement")
                        .sentimentScore(new BigDecimal("0.18"))
                        .build()
        );

        InvestAssistantV3Dto.Recommendation recommendation = engine.buildRecommendation(
                InvestMarket.US,
                summary,
                priceSnapshot,
                indicators,
                newsIssues,
                InvestAssistantV3Dto.EtfProfile.builder()
                        .etf(false)
                        .summary("이 자산에는 개별 종목형 분석을 적용하고 있습니다.")
                        .build(),
                InvestAssistantV3Dto.PriceRiskSnapshot.builder()
                        .annualizedVolatility(BigDecimal.valueOf(18))
                        .maxDrawdown(BigDecimal.valueOf(-9))
                        .dailyValueAtRisk95(BigDecimal.valueOf(1.2))
                        .riskScore(82)
                        .riskLabel("LOW")
                        .build(),
                null,
                InvestAssistantV3Dto.StrategyBacktestSnapshot.builder()
                        .benchmarkReturn(BigDecimal.valueOf(12))
                        .strategyReturn(BigDecimal.valueOf(18))
                        .benchmarkMaxDrawdown(BigDecimal.valueOf(-14))
                        .strategyMaxDrawdown(BigDecimal.valueOf(-8))
                        .signal("OUTPERFORMED")
                        .build(),
                null);

        assertEquals("NEUTRAL", recommendation.getSignal());
        assertTrue(recommendation.getBuyPercent() > recommendation.getSellPercent());
        assertTrue(recommendation.getConfidence() >= 70);
        assertTrue(recommendation.getReasons().size() >= 2);
    }

    @Test
    void buildsLowConfidenceNeutralRecommendationWhenInputsAreMissing() {
        InvestAssistantV3Dto.Recommendation recommendation = engine.buildRecommendation(
                InvestMarket.KR,
                null,
                null,
                null,
                List.of(),
                InvestAssistantV3Dto.EtfProfile.builder()
                        .etf(false)
                        .summary("이 자산에는 개별 종목형 분석을 적용하고 있습니다.")
                        .build(),
                null,
                null,
                null,
                null);

        assertEquals("NEUTRAL", recommendation.getSignal());
        assertEquals(20, recommendation.getConfidence());
        assertNotNull(recommendation.getFactors());
        assertTrue(recommendation.getFactors().stream().allMatch(item -> "UNKNOWN".equals(item.getSignal())));
    }

    @Test
    void includesPriceRiskFactorInRecommendationWhenRiskSnapshotExists() {
        InvestAssistantV3Dto.PriceRiskSnapshot riskSnapshot = InvestAssistantV3Dto.PriceRiskSnapshot.builder()
                .annualizedVolatility(BigDecimal.valueOf(62))
                .maxDrawdown(BigDecimal.valueOf(-42))
                .dailyValueAtRisk95(BigDecimal.valueOf(5.4))
                .riskScore(28)
                .riskLabel("HIGH")
                .build();

        InvestAssistantV3Dto.Recommendation recommendation = engine.buildRecommendation(
                InvestMarket.KR,
                null,
                null,
                null,
                List.of(),
                InvestAssistantV3Dto.EtfProfile.builder()
                        .etf(false)
                        .summary("이 자산에는 개별 종목형 분석을 적용하고 있습니다.")
                        .build(),
                riskSnapshot,
                null,
                null,
                null);

        InvestAssistantV3Dto.FactorScore riskFactor = recommendation.getFactors().stream()
                .filter(item -> "price_risk".equals(item.getKey()))
                .findFirst()
                .orElseThrow();

        assertEquals("NEGATIVE", riskFactor.getSignal());
        assertEquals(28, riskFactor.getScore());
        assertTrue(recommendation.getRisks().stream().anyMatch(item -> item.contains("일간 VaR")));
    }

    @Test
    void includesRiskAdjustedReturnFactorWhenSnapshotExists() {
        InvestAssistantV3Dto.RiskAdjustedReturnSnapshot riskAdjustedSnapshot = InvestAssistantV3Dto.RiskAdjustedReturnSnapshot.builder()
                .tradingDays(260)
                .annualizedReturn(BigDecimal.valueOf(17.8))
                .annualizedVolatility(BigDecimal.valueOf(24.8))
                .downsideDeviation(BigDecimal.valueOf(13.2))
                .sharpeRatio(BigDecimal.valueOf(0.72))
                .sortinoRatio(BigDecimal.valueOf(1.35))
                .calmarRatio(BigDecimal.valueOf(1.21))
                .positiveDayRatio(BigDecimal.valueOf(54.6))
                .efficiencyScore(68)
                .efficiencyLabel("BALANCED")
                .build();

        InvestAssistantV3Dto.Recommendation recommendation = engine.buildRecommendation(
                InvestMarket.KR,
                null,
                null,
                null,
                List.of(),
                InvestAssistantV3Dto.EtfProfile.builder()
                        .etf(false)
                        .summary("individual stock analysis applies")
                        .build(),
                null,
                riskAdjustedSnapshot,
                null,
                null);

        InvestAssistantV3Dto.FactorScore factor = recommendation.getFactors().stream()
                .filter(item -> "risk_adjusted_return".equals(item.getKey()))
                .findFirst()
                .orElseThrow();

        assertEquals("POSITIVE", factor.getSignal());
        assertEquals(68, factor.getScore());
        assertTrue(recommendation.getReasons().stream().anyMatch(item -> item.contains("Sharpe")));
    }

    @Test
    void includesStrategyBacktestFactorWhenBacktestSnapshotExists() {
        InvestAssistantV3Dto.StrategyBacktestSnapshot backtestSnapshot = InvestAssistantV3Dto.StrategyBacktestSnapshot.builder()
                .benchmarkReturn(BigDecimal.valueOf(6))
                .strategyReturn(BigDecimal.valueOf(17))
                .benchmarkMaxDrawdown(BigDecimal.valueOf(-22))
                .strategyMaxDrawdown(BigDecimal.valueOf(-11))
                .signal("OUTPERFORMED")
                .build();

        InvestAssistantV3Dto.Recommendation recommendation = engine.buildRecommendation(
                InvestMarket.KR,
                null,
                null,
                null,
                List.of(),
                InvestAssistantV3Dto.EtfProfile.builder()
                        .etf(false)
                        .summary("이 자산에는 개별 종목형 분석을 적용하고 있습니다.")
                        .build(),
                null,
                null,
                backtestSnapshot,
                null);

        InvestAssistantV3Dto.FactorScore strategyFactor = recommendation.getFactors().stream()
                .filter(item -> "strategy_backtest".equals(item.getKey()))
                .findFirst()
                .orElseThrow();

        assertEquals("POSITIVE", strategyFactor.getSignal());
        assertTrue(strategyFactor.getScore() >= 65);
        assertTrue(recommendation.getReasons().stream().anyMatch(item -> item.contains("SMA20/SMA60")));
    }

    @Test
    void includesScenarioStressFactorWhenWorstLossSnapshotExists() {
        InvestAssistantV3Dto.ScenarioStressSnapshot stressSnapshot = InvestAssistantV3Dto.ScenarioStressSnapshot.builder()
                .tradingDays(260)
                .riskLabel("HIGH")
                .cases(List.of(
                        InvestAssistantV3Dto.ScenarioStressCase.builder()
                                .horizon("20거래일")
                                .horizonTradingDays(20)
                                .worstReturn(BigDecimal.valueOf(-32))
                                .startDate("2025-03-03")
                                .endDate("2025-03-31")
                                .build()))
                .summary("20거래일 최악 구간 -32%")
                .notes(List.of())
                .build();

        InvestAssistantV3Dto.Recommendation recommendation = engine.buildRecommendation(
                InvestMarket.KR,
                null,
                null,
                null,
                List.of(),
                InvestAssistantV3Dto.EtfProfile.builder()
                        .etf(false)
                        .summary("이 자산에는 개별 종목형 분석을 적용하고 있습니다.")
                        .build(),
                null,
                null,
                null,
                stressSnapshot);

        InvestAssistantV3Dto.FactorScore stressFactor = recommendation.getFactors().stream()
                .filter(item -> "scenario_stress".equals(item.getKey()))
                .findFirst()
                .orElseThrow();

        assertEquals("NEGATIVE", stressFactor.getSignal());
        assertEquals(34, stressFactor.getScore());
        assertTrue(recommendation.getRisks().stream().anyMatch(item -> item.contains("최악 구간")));
    }
}
