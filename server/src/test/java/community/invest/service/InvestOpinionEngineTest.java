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
                        .summary("Single-stock style analysis is being used for this asset.")
                        .build());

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
                        .summary("Single-stock style analysis is being used for this asset.")
                        .build());

        assertEquals("NEUTRAL", recommendation.getSignal());
        assertEquals(20, recommendation.getConfidence());
        assertNotNull(recommendation.getFactors());
        assertTrue(recommendation.getFactors().stream().allMatch(item -> "UNKNOWN".equals(item.getSignal())));
    }
}
