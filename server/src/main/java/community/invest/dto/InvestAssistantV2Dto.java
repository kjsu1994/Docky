package community.invest.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

public class InvestAssistantV2Dto {

    @Getter
    @Builder
    @AllArgsConstructor
    public static class AnalysisResponse {
        private String market;
        private String symbol;
        private String companyName;
        private AssetOverview overview;
        private InvestAssistantDto.PriceSnapshot priceSnapshot;
        private InvestAssistantDto.FinancialSummary financialSummary;
        private TechnicalIndicators technicalIndicators;
        private List<NewsIssue> newsIssues;
        private List<ComparisonItem> comparisons;
        private InvestAssistantDto.Opinion opinion;
        private List<String> limitations;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class AssetOverview {
        private String source;
        private String exchange;
        private String currency;
        private String sector;
        private String industry;
        private String description;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class TechnicalIndicators {
        private BigDecimal sma20;
        private BigDecimal sma50;
        private BigDecimal sma200;
        private BigDecimal rsi14;
        private BigDecimal macd;
        private BigDecimal macdSignal;
        private BigDecimal macdHistogram;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class NewsIssue {
        private String title;
        private String source;
        private String publishedAt;
        private String summary;
        private String url;
        private BigDecimal sentimentScore;
        private String sentimentLabel;
        private List<String> relatedSymbols;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class ComparisonItem {
        private String symbol;
        private String companyName;
        private String sector;
        private BigDecimal price;
        private BigDecimal changePercent;
        private BigDecimal marketCap;
        private BigDecimal per;
        private BigDecimal revenueGrowthRate;
        private String opinionTag;
    }
}
