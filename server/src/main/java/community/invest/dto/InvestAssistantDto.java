package community.invest.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.util.List;

public class InvestAssistantDto {

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AnalysisRequest {

        @NotBlank(message = "market은 KR 또는 US여야 합니다.")
        @Pattern(regexp = "KR|US", message = "market은 KR 또는 US여야 합니다.")
        private String market;

        @NotBlank(message = "종목코드를 입력해주세요.")
        private String symbol;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class SymbolSuggestResponse {
        private String market;
        private String query;
        private List<SymbolCandidate> items;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class SymbolCandidate {
        private String symbol;
        private String companyName;
        private String displayName;
        private String exchange;
        private String assetType;
        private String currency;
        private String region;
        private BigDecimal matchScore;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class AnalysisResponse {
        private String market;
        private String symbol;
        private String companyName;
        private PriceSnapshot priceSnapshot;
        private FinancialSummary financialSummary;
        private Opinion opinion;
        private List<String> limitations;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class FinancialSummary {
        private String source;
        private Integer businessYear;
        private String reportCode;
        private BigDecimal revenue;
        private BigDecimal operatingIncome;
        private BigDecimal netIncome;
        private BigDecimal totalAssets;
        private BigDecimal totalLiabilities;
        private BigDecimal totalEquity;
        private BigDecimal currentAssets;
        private BigDecimal currentLiabilities;
        private BigDecimal debtRatio;
        private BigDecimal currentRatio;
        private BigDecimal revenueGrowthRate;
        private BigDecimal operatingIncomeGrowthRate;
        private BigDecimal netIncomeGrowthRate;
        private String currency;
        private BigDecimal marketCap;
        private BigDecimal per;
        private BigDecimal eps;
        private BigDecimal ebitda;
        private BigDecimal profitMargin;
        private BigDecimal returnOnEquity;
        private BigDecimal dividendPerShare;
        private BigDecimal dividendYield;
        private BigDecimal dividendGrowthRate;
        private BigDecimal dividendPayoutRatio;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class PriceSnapshot {
        private String source;
        private String asOfDate;
        private BigDecimal price;
        private BigDecimal changeAmount;
        private BigDecimal changePercent;
        private BigDecimal open;
        private BigDecimal high;
        private BigDecimal low;
        private BigDecimal previousClose;
        private BigDecimal volume;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class Opinion {
        private String signal;
        private Integer score;
        private String summary;
        private List<String> positives;
        private List<String> risks;
    }
}
