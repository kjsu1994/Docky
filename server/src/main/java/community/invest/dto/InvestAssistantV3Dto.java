package community.invest.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

public class InvestAssistantV3Dto {

    @Getter
    @Builder
    @AllArgsConstructor
    public static class AnalysisResponse {
        private String market;
        private String symbol;
        private String companyName;
        private List<String> availableSections;
        private InvestAssistantV2Dto.AssetOverview overview;
        private InvestAssistantDto.PriceSnapshot priceSnapshot;
        private InvestAssistantDto.FinancialSummary financialSummary;
        private ValuationSnapshot valuation;
        private InvestAssistantV2Dto.TechnicalIndicators technicalIndicators;
        private PriceRiskSnapshot priceRiskSnapshot;
        private RiskAdjustedReturnSnapshot riskAdjustedReturnSnapshot;
        private StrategyBacktestSnapshot strategyBacktestSnapshot;
        private ScenarioStressSnapshot scenarioStressSnapshot;
        private SentimentSnapshot sentimentSnapshot;
        private List<InvestAssistantV2Dto.NewsIssue> newsIssues;
        private KrFinancialSnapshot krFinancialSnapshot;
        private List<KrFinancialHistoryPoint> krFinancialHistory;
        private List<KrQuarterlyEarningsPoint> krQuarterlyEarnings;
        private DividendSnapshot dividendSnapshot;
        private EtfProfile etfProfile;
        private Recommendation recommendation;
        private List<String> limitations;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class RiskAdjustedReturnSnapshot {
        private Integer tradingDays;
        private BigDecimal totalReturn;
        private BigDecimal annualizedReturn;
        private BigDecimal annualizedVolatility;
        private BigDecimal downsideDeviation;
        private BigDecimal sharpeRatio;
        private BigDecimal sortinoRatio;
        private BigDecimal calmarRatio;
        private BigDecimal positiveDayRatio;
        private Integer efficiencyScore;
        private String efficiencyLabel;
        private List<String> notes;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class PriceRiskSnapshot {
        private Integer tradingDays;
        private BigDecimal trailingReturn3m;
        private BigDecimal trailingReturn1y;
        private BigDecimal annualizedVolatility;
        private BigDecimal averageDailyMove;
        private BigDecimal maxDrawdown;
        private BigDecimal dailyValueAtRisk95;
        private Integer riskScore;
        private String riskLabel;
        private List<String> notes;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class ScenarioStressSnapshot {
        private Integer tradingDays;
        private List<ScenarioStressCase> cases;
        private String riskLabel;
        private String summary;
        private List<String> notes;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class ScenarioStressCase {
        private String horizon;
        private Integer horizonTradingDays;
        private BigDecimal worstReturn;
        private String startDate;
        private String endDate;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class StrategyBacktestSnapshot {
        private String strategyName;
        private Integer tradingDays;
        private BigDecimal benchmarkReturn;
        private BigDecimal strategyReturn;
        private BigDecimal benchmarkMaxDrawdown;
        private BigDecimal strategyMaxDrawdown;
        private BigDecimal exposurePercent;
        private Integer tradeCount;
        private BigDecimal winRate;
        private String signal;
        private String summary;
        private List<String> notes;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class ValuationSnapshot {
        private BigDecimal marketCap;
        private BigDecimal per;
        private BigDecimal eps;
        private BigDecimal ebitda;
        private BigDecimal dividendYield;
        private BigDecimal profitMargin;
        private BigDecimal returnOnEquity;
        private BigDecimal debtRatio;
        private BigDecimal currentRatio;
        private BigDecimal revenueGrowthRate;
        private String valuationLabel;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class SentimentSnapshot {
        private Integer articleCount;
        private Integer positiveCount;
        private Integer neutralCount;
        private Integer negativeCount;
        private BigDecimal averageSentimentScore;
        private String sentimentLabel;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class EtfProfile {
        private Boolean etf;
        private String summary;
        private List<String> highlights;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class KrFinancialSnapshot {
        private BigDecimal revenue;
        private BigDecimal operatingIncome;
        private BigDecimal netIncome;
        private BigDecimal totalAssets;
        private BigDecimal totalLiabilities;
        private BigDecimal totalEquity;
        private BigDecimal profitMargin;
        private BigDecimal returnOnEquity;
        private BigDecimal debtRatio;
        private BigDecimal currentRatio;
        private BigDecimal revenueGrowthRate;
        private BigDecimal operatingIncomeGrowthRate;
        private BigDecimal netIncomeGrowthRate;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class DividendSnapshot {
        private BigDecimal dividendPerShare;
        private BigDecimal dividendYield;
        private BigDecimal dividendGrowthRate;
        private BigDecimal dividendPayoutRatio;
        private String dividendLabel;
        private List<DividendHistoryPoint> history;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class DividendHistoryPoint {
        private Integer businessYear;
        private BigDecimal dividendPerShare;
        private BigDecimal reportedDividendYield;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class KrFinancialHistoryPoint {
        private Integer businessYear;
        private BigDecimal revenue;
        private BigDecimal operatingIncome;
        private BigDecimal netIncome;
        private BigDecimal totalEquity;
        private BigDecimal profitMargin;
        private BigDecimal returnOnEquity;
        private BigDecimal debtRatio;
        private BigDecimal currentRatio;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class KrQuarterlyEarningsPoint {
        private String periodLabel;
        private Integer businessYear;
        private String quarter;
        private BigDecimal revenue;
        private BigDecimal revenueQoq;
        private BigDecimal operatingIncome;
        private BigDecimal operatingIncomeQoq;
        private BigDecimal netIncome;
        private BigDecimal netIncomeQoq;
        private BigDecimal operatingMargin;
        private BigDecimal netMargin;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class Recommendation {
        private Integer buyPercent;
        private Integer neutralPercent;
        private Integer sellPercent;
        private Integer confidence;
        private String signal;
        private String summary;
        private List<String> reasons;
        private List<String> risks;
        private List<FactorScore> factors;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class FactorScore {
        private String key;
        private String label;
        private Integer score;
        private Integer weight;
        private String signal;
        private String summary;
    }
}
