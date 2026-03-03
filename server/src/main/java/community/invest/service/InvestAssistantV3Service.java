package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import community.invest.dto.InvestAssistantV3Dto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class InvestAssistantV3Service {

    private static final int MAX_COMPARE_SYMBOLS = 3;

    private final DartFinancialStatementService dartFinancialStatementService;
    private final AlphaVantageInvestService alphaVantageInvestService;
    private final KisInvestPriceService kisInvestPriceService;
    private final KrInvestNewsService krInvestNewsService;
    private final InvestOpinionEngine investOpinionEngine;

    public InvestAssistantV3Dto.AnalysisResponse analyze(String marketValue, String symbol, List<String> compareSymbols) {
        InvestMarket market = InvestMarket.from(marketValue);
        return market == InvestMarket.KR
                ? analyzeKr(symbol, compareSymbols)
                : analyzeUs(symbol, compareSymbols);
    }

    private InvestAssistantV3Dto.AnalysisResponse analyzeKr(String symbol, List<String> compareSymbols) {
        List<String> limitations = new ArrayList<>();
        List<String> availableSections = new ArrayList<>();

        DartFinancialStatementService.DartAnalysisResult result = dartFinancialStatementService.getLatestAnnualSummary(symbol);
        InvestAssistantDto.FinancialSummary financialSummary = result.getSummary();
        availableSections.add("financial_summary");

        InvestAssistantDto.PriceSnapshot priceSnapshot = null;
        if (kisInvestPriceService.isConfigured()) {
            try {
                priceSnapshot = kisInvestPriceService.getPriceSnapshot(InvestMarket.KR, symbol);
                if (priceSnapshot != null) {
                    availableSections.add("price_snapshot");
                }
            } catch (BusinessLogicException ex) {
                limitations.add("KR KIS quote issue: " + ex.getMessage());
            }
        } else {
            limitations.add("KR real-time quote is empty until KIS app key/app secret are configured.");
        }

        InvestAssistantV3Dto.DividendSnapshot dividendSnapshot = buildKrDividendSnapshot(result.getDividendData(), priceSnapshot);
        if (dividendSnapshot != null) {
            availableSections.add("dividend_snapshot");
            financialSummary = mergeDividendYield(financialSummary, dividendSnapshot);
        }

        InvestAssistantV3Dto.KrFinancialSnapshot krFinancialSnapshot = buildKrFinancialSnapshot(financialSummary);
        List<InvestAssistantV3Dto.KrFinancialHistoryPoint> krFinancialHistory = buildKrFinancialHistory(result.getAnnualSummaries());
        List<InvestAssistantV3Dto.KrQuarterlyEarningsPoint> krQuarterlyEarnings = result.getQuarterlyEarnings();
        if (!krFinancialHistory.isEmpty()) {
            availableSections.add("kr_financial_history");
        }
        if (krQuarterlyEarnings != null && !krQuarterlyEarnings.isEmpty()) {
            availableSections.add("kr_quarterly_earnings");
        }

        List<InvestAssistantV2Dto.NewsIssue> newsIssues = List.of();
        try {
            newsIssues = krInvestNewsService.getNewsIssues(result.getCompanyName());
            if (!newsIssues.isEmpty()) {
                availableSections.add("news_issues");
            }
        } catch (BusinessLogicException ex) {
            limitations.add("KR news provider issue: " + ex.getMessage());
        }

        List<InvestAssistantV2Dto.ComparisonItem> comparisons = new ArrayList<>();
        for (String compareSymbol : sanitizeCompareSymbols(symbol, compareSymbols)) {
            try {
                comparisons.add(buildKrComparison(compareSymbol));
            } catch (BusinessLogicException ex) {
                limitations.add("KR comparison skipped for " + compareSymbol + ": " + ex.getMessage());
            }
        }
        if (!comparisons.isEmpty()) {
            availableSections.add("comparisons");
        }

        limitations.add("KR technical indicators, ETF holdings, and analyst consensus are not integrated yet.");

        InvestAssistantV3Dto.EtfProfile etfProfile = buildEtfProfile(InvestMarket.KR, result.getCompanyName(), null);
        InvestAssistantV3Dto.Recommendation recommendation = investOpinionEngine.buildRecommendation(
                InvestMarket.KR, financialSummary, priceSnapshot, null, newsIssues, etfProfile);

        return InvestAssistantV3Dto.AnalysisResponse.builder()
                .market("KR")
                .symbol(symbol)
                .companyName(result.getCompanyName())
                .availableSections(availableSections)
                .overview(null)
                .priceSnapshot(priceSnapshot)
                .financialSummary(financialSummary)
                .valuation(buildValuationSnapshot(financialSummary))
                .technicalIndicators(null)
                .sentimentSnapshot(buildSentimentSnapshot(newsIssues))
                .newsIssues(newsIssues)
                .krFinancialSnapshot(krFinancialSnapshot)
                .krFinancialHistory(krFinancialHistory)
                .krQuarterlyEarnings(krQuarterlyEarnings)
                .dividendSnapshot(dividendSnapshot)
                .etfProfile(etfProfile)
                .comparisons(comparisons)
                .recommendation(recommendation)
                .limitations(limitations)
                .build();
    }

    private InvestAssistantV3Dto.AnalysisResponse analyzeUs(String symbol, List<String> compareSymbols) {
        List<String> limitations = new ArrayList<>();
        List<String> availableSections = new ArrayList<>();

        AlphaVantageInvestService.UsProfilePayload profile = null;
        InvestAssistantDto.PriceSnapshot alphaPriceSnapshot = null;
        InvestAssistantDto.PriceSnapshot kisPriceSnapshot = null;
        InvestAssistantV2Dto.TechnicalIndicators technicalIndicators = null;
        List<InvestAssistantV2Dto.NewsIssue> newsIssues = List.of();

        try {
            profile = alphaVantageInvestService.getCompanyProfile(symbol);
            availableSections.add("overview");
            availableSections.add("financial_summary");
        } catch (BusinessLogicException ex) {
            limitations.add("US overview/fundamentals provider issue: " + ex.getMessage());
        }
        try {
            alphaPriceSnapshot = alphaVantageInvestService.getPriceSnapshot(symbol);
            availableSections.add("price_snapshot");
        } catch (BusinessLogicException ex) {
            limitations.add("US Alpha Vantage quote issue: " + ex.getMessage());
        }
        if (kisInvestPriceService.isConfigured()) {
            try {
                kisPriceSnapshot = kisInvestPriceService.getPriceSnapshot(InvestMarket.US, symbol);
            } catch (BusinessLogicException ex) {
                limitations.add("US KIS quote issue: " + ex.getMessage());
            }
        } else {
            limitations.add("US real-time quote is using fallback data until KIS credentials are configured.");
        }
        try {
            technicalIndicators = alphaVantageInvestService.getTechnicalIndicators(symbol);
            if (technicalIndicators != null) {
                availableSections.add("technical_indicators");
            }
        } catch (BusinessLogicException ex) {
            limitations.add("US technical-indicator provider issue: " + ex.getMessage());
        }
        try {
            newsIssues = alphaVantageInvestService.getNewsIssues(symbol);
            if (!newsIssues.isEmpty()) {
                availableSections.add("news_issues");
            }
        } catch (BusinessLogicException ex) {
            limitations.add("US news provider issue: " + ex.getMessage());
        }

        if (profile == null && alphaPriceSnapshot == null && kisPriceSnapshot == null
                && technicalIndicators == null && newsIssues.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "No US invest data could be resolved for symbol: " + symbol);
        }

        List<InvestAssistantV2Dto.ComparisonItem> comparisons = new ArrayList<>();
        for (String compareSymbol : sanitizeCompareSymbols(symbol, compareSymbols)) {
            try {
                comparisons.add(buildUsComparison(compareSymbol));
            } catch (BusinessLogicException ex) {
                limitations.add("US comparison skipped for " + compareSymbol + ": " + ex.getMessage());
            }
        }
        if (!comparisons.isEmpty()) {
            availableSections.add("comparisons");
        }

        limitations.add("ETF holdings, fund flows, options activity, and analyst consensus are not integrated yet.");

        InvestAssistantDto.FinancialSummary financialSummary = profile == null ? null : profile.getFinancialSummary();
        InvestAssistantDto.PriceSnapshot priceSnapshot = kisPriceSnapshot != null ? kisPriceSnapshot : alphaPriceSnapshot;
        InvestAssistantV3Dto.EtfProfile etfProfile = buildEtfProfile(
                InvestMarket.US,
                profile == null ? symbol : profile.getCompanyName(),
                profile == null ? null : profile.getOverview());

        InvestAssistantV3Dto.Recommendation recommendation = investOpinionEngine.buildRecommendation(
                InvestMarket.US, financialSummary, priceSnapshot, technicalIndicators, newsIssues, etfProfile);

        return InvestAssistantV3Dto.AnalysisResponse.builder()
                .market("US")
                .symbol(symbol)
                .companyName(profile == null ? symbol : profile.getCompanyName())
                .availableSections(availableSections)
                .overview(profile == null ? null : profile.getOverview())
                .priceSnapshot(priceSnapshot)
                .financialSummary(financialSummary)
                .valuation(buildValuationSnapshot(financialSummary))
                .technicalIndicators(technicalIndicators)
                .sentimentSnapshot(buildSentimentSnapshot(newsIssues))
                .newsIssues(newsIssues)
                .etfProfile(etfProfile)
                .comparisons(comparisons)
                .recommendation(recommendation)
                .limitations(limitations)
                .build();
    }

    private List<String> sanitizeCompareSymbols(String symbol, List<String> compareSymbols) {
        if (compareSymbols == null || compareSymbols.isEmpty()) {
            return List.of();
        }

        List<String> sanitized = new ArrayList<>();
        String primary = symbol.trim().toUpperCase(Locale.ROOT);
        for (String compareSymbol : compareSymbols) {
            if (compareSymbol == null) {
                continue;
            }

            String normalized = compareSymbol.trim().toUpperCase(Locale.ROOT);
            if (normalized.isEmpty() || normalized.equals(primary) || sanitized.contains(normalized)) {
                continue;
            }

            sanitized.add(normalized);
            if (sanitized.size() == MAX_COMPARE_SYMBOLS) {
                break;
            }
        }
        return sanitized;
    }

    private InvestAssistantV2Dto.ComparisonItem buildKrComparison(String symbol) {
        DartFinancialStatementService.DartAnalysisResult result = dartFinancialStatementService.getLatestAnnualSummary(symbol);
        InvestAssistantDto.FinancialSummary summary = result.getSummary();
        InvestAssistantDto.Opinion opinion = investOpinionEngine.buildOpinion(InvestMarket.KR, summary);
        InvestAssistantDto.PriceSnapshot priceSnapshot = null;
        if (kisInvestPriceService.isConfigured()) {
            priceSnapshot = kisInvestPriceService.getPriceSnapshot(InvestMarket.KR, symbol);
        }

        return InvestAssistantV2Dto.ComparisonItem.builder()
                .symbol(symbol)
                .companyName(result.getCompanyName())
                .sector(null)
                .price(priceSnapshot == null ? null : priceSnapshot.getPrice())
                .changePercent(priceSnapshot == null ? null : priceSnapshot.getChangePercent())
                .marketCap(summary.getMarketCap())
                .per(summary.getPer())
                .revenueGrowthRate(summary.getRevenueGrowthRate())
                .opinionTag(opinion.getSignal())
                .build();
    }

    private InvestAssistantV2Dto.ComparisonItem buildUsComparison(String symbol) {
        InvestAssistantV2Dto.ComparisonItem alphaItem = alphaVantageInvestService.getComparisonItem(symbol);
        if (!kisInvestPriceService.isConfigured()) {
            return alphaItem;
        }

        try {
            InvestAssistantDto.PriceSnapshot priceSnapshot = kisInvestPriceService.getPriceSnapshot(InvestMarket.US, symbol);
            return InvestAssistantV2Dto.ComparisonItem.builder()
                    .symbol(alphaItem.getSymbol())
                    .companyName(alphaItem.getCompanyName())
                    .sector(alphaItem.getSector())
                    .price(priceSnapshot == null ? alphaItem.getPrice() : priceSnapshot.getPrice())
                    .changePercent(priceSnapshot == null ? alphaItem.getChangePercent() : priceSnapshot.getChangePercent())
                    .marketCap(alphaItem.getMarketCap())
                    .per(alphaItem.getPer())
                    .revenueGrowthRate(alphaItem.getRevenueGrowthRate())
                    .opinionTag(alphaItem.getOpinionTag())
                    .build();
        } catch (BusinessLogicException ex) {
            return alphaItem;
        }
    }

    private InvestAssistantV3Dto.ValuationSnapshot buildValuationSnapshot(InvestAssistantDto.FinancialSummary summary) {
        if (summary == null) {
            return null;
        }

        return InvestAssistantV3Dto.ValuationSnapshot.builder()
                .marketCap(summary.getMarketCap())
                .per(summary.getPer())
                .eps(summary.getEps())
                .ebitda(summary.getEbitda())
                .dividendYield(summary.getDividendYield())
                .profitMargin(summary.getProfitMargin())
                .returnOnEquity(summary.getReturnOnEquity())
                .debtRatio(summary.getDebtRatio())
                .currentRatio(summary.getCurrentRatio())
                .revenueGrowthRate(summary.getRevenueGrowthRate())
                .valuationLabel(resolveValuationLabel(summary))
                .build();
    }

    private InvestAssistantDto.FinancialSummary mergeDividendYield(
            InvestAssistantDto.FinancialSummary summary,
            InvestAssistantV3Dto.DividendSnapshot dividendSnapshot) {
        if (summary == null || dividendSnapshot == null) {
            return summary;
        }
        return InvestAssistantDto.FinancialSummary.builder()
                .source(summary.getSource())
                .businessYear(summary.getBusinessYear())
                .reportCode(summary.getReportCode())
                .revenue(summary.getRevenue())
                .operatingIncome(summary.getOperatingIncome())
                .netIncome(summary.getNetIncome())
                .totalAssets(summary.getTotalAssets())
                .totalLiabilities(summary.getTotalLiabilities())
                .totalEquity(summary.getTotalEquity())
                .currentAssets(summary.getCurrentAssets())
                .currentLiabilities(summary.getCurrentLiabilities())
                .debtRatio(summary.getDebtRatio())
                .currentRatio(summary.getCurrentRatio())
                .revenueGrowthRate(summary.getRevenueGrowthRate())
                .operatingIncomeGrowthRate(summary.getOperatingIncomeGrowthRate())
                .netIncomeGrowthRate(summary.getNetIncomeGrowthRate())
                .currency(summary.getCurrency())
                .marketCap(summary.getMarketCap())
                .per(summary.getPer())
                .eps(summary.getEps())
                .ebitda(summary.getEbitda())
                .profitMargin(summary.getProfitMargin())
                .returnOnEquity(summary.getReturnOnEquity())
                .dividendPerShare(summary.getDividendPerShare())
                .dividendYield(dividendSnapshot.getDividendYield())
                .dividendGrowthRate(summary.getDividendGrowthRate())
                .dividendPayoutRatio(summary.getDividendPayoutRatio())
                .build();
    }

    private InvestAssistantV3Dto.KrFinancialSnapshot buildKrFinancialSnapshot(InvestAssistantDto.FinancialSummary summary) {
        if (summary == null) {
            return null;
        }
        return InvestAssistantV3Dto.KrFinancialSnapshot.builder()
                .revenue(summary.getRevenue())
                .operatingIncome(summary.getOperatingIncome())
                .netIncome(summary.getNetIncome())
                .totalAssets(summary.getTotalAssets())
                .totalLiabilities(summary.getTotalLiabilities())
                .totalEquity(summary.getTotalEquity())
                .profitMargin(summary.getProfitMargin())
                .returnOnEquity(summary.getReturnOnEquity())
                .debtRatio(summary.getDebtRatio())
                .currentRatio(summary.getCurrentRatio())
                .revenueGrowthRate(summary.getRevenueGrowthRate())
                .operatingIncomeGrowthRate(summary.getOperatingIncomeGrowthRate())
                .netIncomeGrowthRate(summary.getNetIncomeGrowthRate())
                .build();
    }

    private List<InvestAssistantV3Dto.KrFinancialHistoryPoint> buildKrFinancialHistory(
            List<InvestAssistantDto.FinancialSummary> annualSummaries) {
        if (annualSummaries == null || annualSummaries.isEmpty()) {
            return List.of();
        }

        List<InvestAssistantV3Dto.KrFinancialHistoryPoint> history = new ArrayList<>();
        for (InvestAssistantDto.FinancialSummary item : annualSummaries) {
            if (item == null || item.getBusinessYear() == null) {
                continue;
            }
            history.add(InvestAssistantV3Dto.KrFinancialHistoryPoint.builder()
                    .businessYear(item.getBusinessYear())
                    .revenue(item.getRevenue())
                    .operatingIncome(item.getOperatingIncome())
                    .netIncome(item.getNetIncome())
                    .totalEquity(item.getTotalEquity())
                    .profitMargin(item.getProfitMargin())
                    .returnOnEquity(item.getReturnOnEquity())
                    .debtRatio(item.getDebtRatio())
                    .currentRatio(item.getCurrentRatio())
                    .build());
        }
        history.sort((left, right) -> Integer.compare(left.getBusinessYear(), right.getBusinessYear()));
        return history;
    }

    private InvestAssistantV3Dto.DividendSnapshot buildKrDividendSnapshot(
            DartFinancialStatementService.DividendData dividendData,
            InvestAssistantDto.PriceSnapshot priceSnapshot) {
        if (dividendData == null) {
            return null;
        }

        BigDecimal dividendYield = null;
        if (dividendData.getDividendPerShare() != null
                && priceSnapshot != null
                && priceSnapshot.getPrice() != null
                && priceSnapshot.getPrice().compareTo(BigDecimal.ZERO) > 0) {
            dividendYield = dividendData.getDividendPerShare()
                    .multiply(BigDecimal.valueOf(100))
                    .divide(priceSnapshot.getPrice(), 2, RoundingMode.HALF_UP);
        }

        return InvestAssistantV3Dto.DividendSnapshot.builder()
                .dividendPerShare(dividendData.getDividendPerShare())
                .dividendYield(dividendYield)
                .dividendGrowthRate(dividendData.getDividendGrowthRate())
                .dividendPayoutRatio(dividendData.getDividendPayoutRatio())
                .dividendLabel(resolveDividendLabel(dividendYield, dividendData.getDividendGrowthRate()))
                .history(dividendData.getHistory())
                .build();
    }

    private String resolveDividendLabel(BigDecimal dividendYield, BigDecimal dividendGrowthRate) {
        if (dividendYield == null && dividendGrowthRate == null) {
            return "정보 부족";
        }
        if (dividendYield != null && dividendYield.compareTo(BigDecimal.valueOf(3)) >= 0
                && dividendGrowthRate != null && dividendGrowthRate.compareTo(BigDecimal.ZERO) > 0) {
            return "배당 매력 높음";
        }
        if (dividendYield != null && dividendYield.compareTo(BigDecimal.valueOf(1.5)) >= 0) {
            return "배당 안정 구간";
        }
        if (dividendGrowthRate != null && dividendGrowthRate.compareTo(BigDecimal.ZERO) > 0) {
            return "배당 성장 확인";
        }
        return "배당 보통";
    }

    private String resolveValuationLabel(InvestAssistantDto.FinancialSummary summary) {
        if (summary.getPer() == null) {
            return "UNAVAILABLE";
        }
        if (summary.getPer().compareTo(BigDecimal.ZERO) <= 0) {
            return "LOSS_MAKING";
        }
        if (summary.getPer().compareTo(BigDecimal.valueOf(15)) <= 0) {
            return "VALUE_ZONE";
        }
        if (summary.getPer().compareTo(BigDecimal.valueOf(30)) <= 0) {
            return "FAIR_VALUE";
        }
        return "PREMIUM";
    }

    private InvestAssistantV3Dto.SentimentSnapshot buildSentimentSnapshot(List<InvestAssistantV2Dto.NewsIssue> newsIssues) {
        if (newsIssues == null || newsIssues.isEmpty()) {
            return InvestAssistantV3Dto.SentimentSnapshot.builder()
                    .articleCount(0)
                    .positiveCount(0)
                    .neutralCount(0)
                    .negativeCount(0)
                    .averageSentimentScore(null)
                    .sentimentLabel("UNAVAILABLE")
                    .build();
        }

        int positive = 0;
        int neutral = 0;
        int negative = 0;
        BigDecimal total = BigDecimal.ZERO;
        int scored = 0;
        for (InvestAssistantV2Dto.NewsIssue issue : newsIssues) {
            BigDecimal score = issue.getSentimentScore();
            if (score == null) {
                neutral++;
                continue;
            }
            scored++;
            total = total.add(score);
            if (score.compareTo(BigDecimal.valueOf(0.05)) >= 0) {
                positive++;
            } else if (score.compareTo(BigDecimal.valueOf(-0.05)) <= 0) {
                negative++;
            } else {
                neutral++;
            }
        }

        BigDecimal average = scored == 0
                ? null
                : total.divide(BigDecimal.valueOf(scored), 4, RoundingMode.HALF_UP);

        return InvestAssistantV3Dto.SentimentSnapshot.builder()
                .articleCount(newsIssues.size())
                .positiveCount(positive)
                .neutralCount(neutral)
                .negativeCount(negative)
                .averageSentimentScore(average)
                .sentimentLabel(resolveSentimentLabel(average))
                .build();
    }

    private String resolveSentimentLabel(BigDecimal average) {
        if (average == null) {
            return "UNAVAILABLE";
        }
        if (average.compareTo(BigDecimal.valueOf(0.15)) >= 0) {
            return "POSITIVE";
        }
        if (average.compareTo(BigDecimal.valueOf(-0.15)) <= 0) {
            return "NEGATIVE";
        }
        return "MIXED";
    }

    private InvestAssistantV3Dto.EtfProfile buildEtfProfile(
            InvestMarket market,
            String companyName,
            InvestAssistantV2Dto.AssetOverview overview) {
        boolean etf = false;
        if (companyName != null && companyName.toUpperCase(Locale.ROOT).contains("ETF")) {
            etf = true;
        }
        if (overview != null) {
            String description = overview.getDescription() == null ? "" : overview.getDescription().toUpperCase(Locale.ROOT);
            String industry = overview.getIndustry() == null ? "" : overview.getIndustry().toUpperCase(Locale.ROOT);
            etf = etf || description.contains("ETF") || industry.contains("ETF");
        }

        List<String> highlights = new ArrayList<>();
        if (etf) {
            highlights.add(market == InvestMarket.US
                    ? "US ETF profile is inferred from provider description only."
                    : "KR ETF profile still needs a dedicated market-data provider.");
            if (overview != null && overview.getExchange() != null) {
                highlights.add("Listed on " + overview.getExchange() + ".");
            }
        }

        return InvestAssistantV3Dto.EtfProfile.builder()
                .etf(etf)
                .summary(etf
                        ? "ETF-like asset detected. Holdings, AUM, expense ratio, and distribution data are not integrated yet."
                        : "Single-stock style analysis is being used for this asset.")
                .highlights(highlights)
                .build();
    }
}
