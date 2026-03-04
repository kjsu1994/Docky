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
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class InvestAssistantV3Service {

    private final DartFinancialStatementService dartFinancialStatementService;
    private final SecEdgarInvestService secEdgarInvestService;
    private final KisInvestPriceService kisInvestPriceService;
    private final KisDomesticSymbolDirectoryService kisDomesticSymbolDirectoryService;
    private final KrInvestNewsService krInvestNewsService;
    private final InvestOpinionEngine investOpinionEngine;

    public InvestAssistantV3Dto.AnalysisResponse analyze(String marketValue, String symbol) {
        InvestMarket market = InvestMarket.from(marketValue);
        return market == InvestMarket.KR
                ? analyzeKr(symbol)
                : analyzeUs(symbol);
    }

    private InvestAssistantV3Dto.AnalysisResponse analyzeKr(String symbol) {
        List<String> limitations = new ArrayList<>();
        List<String> availableSections = new ArrayList<>();

        Optional<InvestAssistantDto.SymbolCandidate> krEtfCandidate = findKrEtfCandidate(symbol);
        DartFinancialStatementService.DartAnalysisResult result = resolveKrDartResult(symbol, krEtfCandidate, limitations);
        InvestAssistantDto.FinancialSummary financialSummary = result == null ? null : result.getSummary();
        if (financialSummary != null) {
            availableSections.add("financial_summary");
        }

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

        InvestAssistantV3Dto.DividendSnapshot dividendSnapshot = buildKrDividendSnapshot(
                result == null ? null : result.getDividendData(),
                priceSnapshot);
        if (dividendSnapshot != null) {
            availableSections.add("dividend_snapshot");
            financialSummary = mergeDividendYield(financialSummary, dividendSnapshot);
        }

        InvestAssistantV3Dto.KrFinancialSnapshot krFinancialSnapshot = buildKrFinancialSnapshot(financialSummary);
        List<InvestAssistantV3Dto.KrFinancialHistoryPoint> krFinancialHistory = buildKrFinancialHistory(
                result == null ? List.of() : result.getAnnualSummaries());
        List<InvestAssistantV3Dto.KrQuarterlyEarningsPoint> krQuarterlyEarnings = result == null
                ? List.of()
                : result.getQuarterlyEarnings();
        if (!krFinancialHistory.isEmpty()) {
            availableSections.add("kr_financial_history");
        }
        if (krQuarterlyEarnings != null && !krQuarterlyEarnings.isEmpty()) {
            availableSections.add("kr_quarterly_earnings");
        }

        List<InvestAssistantV2Dto.NewsIssue> newsIssues = List.of();
        if (result != null) {
            try {
                newsIssues = krInvestNewsService.getNewsIssues(result.getCompanyName());
                if (!newsIssues.isEmpty()) {
                    availableSections.add("news_issues");
                }
            } catch (BusinessLogicException ex) {
                limitations.add("KR news provider issue: " + ex.getMessage());
            }
        }

        limitations.add("KR technical indicators, ETF holdings, and analyst consensus are not integrated yet.");
        if (krEtfCandidate.isPresent()) {
            limitations.add("KR ETF profile is using KIS symbol directory and quote data; holdings, AUM, and fee data are not integrated yet.");
        }

        String companyName = result != null
                ? result.getCompanyName()
                : krEtfCandidate.map(InvestAssistantDto.SymbolCandidate::getCompanyName).orElse(symbol);
        InvestAssistantV2Dto.AssetOverview overview = krEtfCandidate.map(this::buildKrEtfOverview).orElse(null);
        InvestAssistantV3Dto.EtfProfile etfProfile = buildEtfProfile(InvestMarket.KR, companyName, overview);
        InvestAssistantV3Dto.Recommendation recommendation = investOpinionEngine.buildRecommendation(
                InvestMarket.KR, financialSummary, priceSnapshot, null, newsIssues, etfProfile);

        return InvestAssistantV3Dto.AnalysisResponse.builder()
                .market("KR")
                .symbol(symbol)
                .companyName(companyName)
                .availableSections(availableSections)
                .overview(overview)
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
                .recommendation(recommendation)
                .limitations(limitations)
                .build();
    }

    private InvestAssistantV3Dto.AnalysisResponse analyzeUs(String symbol) {
        List<String> limitations = new ArrayList<>();
        List<String> availableSections = new ArrayList<>();

        SecEdgarInvestService.UsProfilePayload profile = null;
        InvestAssistantDto.PriceSnapshot priceSnapshot = null;
        InvestAssistantV2Dto.TechnicalIndicators technicalIndicators = null;
        List<InvestAssistantV2Dto.NewsIssue> newsIssues = List.of();

        try {
            profile = secEdgarInvestService.getCompanyProfile(symbol);
            availableSections.add("overview");
            availableSections.add("financial_summary");
        } catch (BusinessLogicException ex) {
            limitations.add("US SEC fundamentals/overview provider issue: " + ex.getMessage());
        }

        if (kisInvestPriceService.isConfigured()) {
            try {
                priceSnapshot = kisInvestPriceService.getPriceSnapshot(InvestMarket.US, symbol);
                if (priceSnapshot != null) {
                    availableSections.add("price_snapshot");
                }
            } catch (BusinessLogicException ex) {
                limitations.add("US KIS quote issue: " + ex.getMessage());
            }
        } else {
            limitations.add("US real-time quote is empty until KIS app key/app secret are configured.");
        }

        try {
            technicalIndicators = secEdgarInvestService.getTechnicalIndicators(symbol);
            if (technicalIndicators != null
                    && (technicalIndicators.getSma20() != null
                    || technicalIndicators.getSma50() != null
                    || technicalIndicators.getSma200() != null
                    || technicalIndicators.getRsi14() != null
                    || technicalIndicators.getMacd() != null)) {
                availableSections.add("technical_indicators");
            }
        } catch (BusinessLogicException ex) {
            limitations.add("US technical-indicator provider issue: " + ex.getMessage());
        }

        if (profile == null && priceSnapshot == null && technicalIndicators == null && newsIssues.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "No US invest data could be resolved for symbol: " + symbol);
        }

        InvestAssistantDto.FinancialSummary financialSummary = secEdgarInvestService.enrichFinancialSummary(profile, priceSnapshot);
        InvestAssistantV3Dto.DividendSnapshot dividendSnapshot = secEdgarInvestService.enrichDividendSnapshot(profile, priceSnapshot);
        if (dividendSnapshot != null) {
            availableSections.add("dividend_snapshot");
            financialSummary = mergeDividendYield(financialSummary, dividendSnapshot);
        }

        limitations.add("US v3 uses SEC EDGAR annual filing data and KIS market data.");
        limitations.add("US news sentiment, fund flows, options activity, and analyst consensus are not integrated yet.");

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
                .dividendSnapshot(dividendSnapshot)
                .etfProfile(etfProfile)
                .recommendation(recommendation)
                .limitations(limitations)
                .build();
    }

    private Optional<InvestAssistantDto.SymbolCandidate> findKrEtfCandidate(String symbol) {
        return kisDomesticSymbolDirectoryService.findBySymbol(symbol)
                .filter(item -> "ETF".equalsIgnoreCase(item.getAssetType()) || "ETN".equalsIgnoreCase(item.getAssetType()));
    }

    private DartFinancialStatementService.DartAnalysisResult resolveKrDartResult(
            String symbol,
            Optional<InvestAssistantDto.SymbolCandidate> krEtfCandidate,
            List<String> limitations) {
        if (krEtfCandidate.isEmpty()) {
            return dartFinancialStatementService.getLatestAnnualSummary(symbol);
        }

        try {
            return dartFinancialStatementService.getLatestAnnualSummary(symbol);
        } catch (BusinessLogicException ex) {
            if (!isKrEtfFallbackTarget(ex)) {
                throw ex;
            }
            limitations.add("KR ETF fallback activated: DART fundamentals are unavailable for this ETF symbol.");
            return null;
        }
    }

    private boolean isKrEtfFallbackTarget(BusinessLogicException ex) {
        return ex.getExceptionCode() == ExceptionCode.INVEST_SYMBOL_NOT_FOUND
                || ex.getExceptionCode() == ExceptionCode.INVEST_DATA_NOT_FOUND;
    }

    private InvestAssistantV2Dto.AssetOverview buildKrEtfOverview(InvestAssistantDto.SymbolCandidate candidate) {
        return InvestAssistantV2Dto.AssetOverview.builder()
                .source("KIS_MASTER")
                .exchange(candidate.getExchange())
                .currency(candidate.getCurrency())
                .sector("ETF")
                .industry(candidate.getAssetType())
                .description("KR ETF fallback profile based on KIS symbol directory metadata.")
                .build();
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
                .dividendPerShare(dividendSnapshot.getDividendPerShare() == null ? summary.getDividendPerShare() : dividendSnapshot.getDividendPerShare())
                .dividendYield(dividendSnapshot.getDividendYield() == null ? summary.getDividendYield() : dividendSnapshot.getDividendYield())
                .dividendGrowthRate(dividendSnapshot.getDividendGrowthRate() == null ? summary.getDividendGrowthRate() : dividendSnapshot.getDividendGrowthRate())
                .dividendPayoutRatio(dividendSnapshot.getDividendPayoutRatio() == null ? summary.getDividendPayoutRatio() : dividendSnapshot.getDividendPayoutRatio())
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
