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
        private SentimentSnapshot sentimentSnapshot;
        private List<InvestAssistantV2Dto.NewsIssue> newsIssues;
        private KrFinancialSnapshot krFinancialSnapshot;
        private List<KrFinancialHistoryPoint> krFinancialHistory;
        private List<KrQuarterlyEarningsPoint> krQuarterlyEarnings;
        private DividendSnapshot dividendSnapshot;
        private EtfProfile etfProfile;
        private List<InvestAssistantV2Dto.ComparisonItem> comparisons;
        private Recommendation recommendation;
        private List<String> limitations;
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
