package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import community.invest.dto.InvestAssistantV3Dto;
import community.invest.dto.InvestChartDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class InvestAssistantV3Service {

    private static final int TECHNICAL_LOOKBACK_MONTHS = 18;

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

        Optional<InvestAssistantDto.SymbolCandidate> krSymbolCandidate = findKrSymbolCandidate(symbol);
        Optional<InvestAssistantDto.SymbolCandidate> krEtfCandidate = krSymbolCandidate.filter(this::isKrEtfOrEtn);
        DartFinancialStatementService.DartAnalysisResult result = resolveKrDartResult(symbol, krSymbolCandidate, limitations);
        InvestAssistantDto.FinancialSummary financialSummary = result == null ? null : result.getSummary();
        if (financialSummary != null) {
            availableSections.add("financial_summary");
        }

        InvestAssistantDto.PriceSnapshot priceSnapshot = null;
        InvestAssistantV2Dto.TechnicalIndicators technicalIndicators = null;
        InvestAssistantV3Dto.PriceRiskSnapshot priceRiskSnapshot = null;
        InvestAssistantV3Dto.RiskAdjustedReturnSnapshot riskAdjustedReturnSnapshot = null;
        InvestAssistantV3Dto.StrategyBacktestSnapshot strategyBacktestSnapshot = null;
        InvestAssistantV3Dto.ScenarioStressSnapshot scenarioStressSnapshot = null;
        if (kisInvestPriceService.isConfigured()) {
            try {
                priceSnapshot = kisInvestPriceService.getPriceSnapshot(InvestMarket.KR, symbol);
                if (priceSnapshot != null) {
                    availableSections.add("price_snapshot");
                }
            } catch (BusinessLogicException ex) {
                limitations.add(InvestProviderIssueMessages.krKisQuoteUnavailable());
            }
            try {
                List<InvestChartDto.CandlePoint> dailyCandles = getKrDailyCandles(symbol);
                technicalIndicators = buildTechnicalIndicators(dailyCandles);
                if (hasTechnicalIndicators(technicalIndicators)) {
                    availableSections.add("technical_indicators");
                }
                priceRiskSnapshot = InvestPriceRiskCalculator.calculate(dailyCandles);
                if (priceRiskSnapshot != null) {
                    availableSections.add("price_risk");
                }
                riskAdjustedReturnSnapshot = InvestRiskAdjustedReturnCalculator.calculate(dailyCandles);
                if (riskAdjustedReturnSnapshot != null) {
                    availableSections.add("risk_adjusted_return");
                }
                strategyBacktestSnapshot = InvestStrategyBacktestCalculator.calculate(dailyCandles);
                if (strategyBacktestSnapshot != null) {
                    availableSections.add("strategy_backtest");
                }
                scenarioStressSnapshot = InvestScenarioStressCalculator.calculate(dailyCandles);
                if (scenarioStressSnapshot != null) {
                    availableSections.add("scenario_stress");
                }
            } catch (BusinessLogicException ex) {
                limitations.add(InvestProviderIssueMessages.krTechnicalIndicatorsUnavailable());
                limitations.add(InvestProviderIssueMessages.krPriceRiskUnavailable());
                limitations.add(InvestProviderIssueMessages.krRiskAdjustedReturnUnavailable());
                limitations.add(InvestProviderIssueMessages.krStrategyBacktestUnavailable());
                limitations.add(InvestProviderIssueMessages.krScenarioStressUnavailable());
            }
        } else {
            limitations.add("KIS 앱 키/시크릿 설정 전까지 국내 실시간 현재가는 비어 있습니다.");
            limitations.add("KIS 앱 키/시크릿 설정 전까지 국내 기술지표는 비어 있습니다.");
            limitations.add("KIS 앱 키/시크릿 설정 전까지 국내 가격 리스크 지표는 비어 있습니다.");
            limitations.add("KIS 앱 키/시크릿 설정 전까지 국내 위험 대비 수익 지표는 비어 있습니다.");
            limitations.add("KIS 앱 키/시크릿 설정 전까지 국내 전략 백테스트는 비어 있습니다.");
            limitations.add("KIS 앱 키/시크릿 설정 전까지 국내 손실 시나리오는 비어 있습니다.");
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
                limitations.add(InvestProviderIssueMessages.krNewsUnavailable());
            }
        }

        limitations.add("국내 ETF 구성종목과 애널리스트 컨센서스는 아직 연동되지 않았습니다.");
        if (krEtfCandidate.isPresent()) {
            limitations.add("국내 ETF 프로필은 KIS 종목 디렉터리와 현재가 데이터를 사용합니다. 구성종목, 순자산, 보수 데이터는 아직 연동되지 않았습니다.");
        }

        String companyName = result != null
                ? result.getCompanyName()
                : krSymbolCandidate.map(InvestAssistantDto.SymbolCandidate::getCompanyName).orElse(symbol);
        InvestAssistantV2Dto.AssetOverview overview = krEtfCandidate.map(this::buildKrEtfOverview).orElse(null);
        InvestAssistantV3Dto.EtfProfile etfProfile = buildEtfProfile(InvestMarket.KR, companyName, overview);
        InvestAssistantV3Dto.Recommendation recommendation = investOpinionEngine.buildRecommendation(
                InvestMarket.KR, financialSummary, priceSnapshot, technicalIndicators, newsIssues, etfProfile, priceRiskSnapshot, riskAdjustedReturnSnapshot, strategyBacktestSnapshot, scenarioStressSnapshot);

        return InvestAssistantV3Dto.AnalysisResponse.builder()
                .market("KR")
                .symbol(symbol)
                .companyName(companyName)
                .availableSections(availableSections)
                .overview(overview)
                .priceSnapshot(priceSnapshot)
                .financialSummary(financialSummary)
                .valuation(buildValuationSnapshot(financialSummary))
                .technicalIndicators(technicalIndicators)
                .priceRiskSnapshot(priceRiskSnapshot)
                .riskAdjustedReturnSnapshot(riskAdjustedReturnSnapshot)
                .strategyBacktestSnapshot(strategyBacktestSnapshot)
                .scenarioStressSnapshot(scenarioStressSnapshot)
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

    private List<InvestChartDto.CandlePoint> getKrDailyCandles(String symbol) {
        return kisInvestPriceService.getDomesticDailyCandles(
                symbol,
                LocalDate.now().minusMonths(TECHNICAL_LOOKBACK_MONTHS));
    }

    private List<InvestChartDto.CandlePoint> getUsDailyCandles(String symbol) {
        return kisInvestPriceService.getOverseasDailyCandles(
                symbol,
                LocalDate.now().minusMonths(TECHNICAL_LOOKBACK_MONTHS));
    }

    private InvestAssistantV2Dto.TechnicalIndicators buildTechnicalIndicators(List<InvestChartDto.CandlePoint> candles) {
        if (candles == null || candles.isEmpty()) {
            return InvestAssistantV2Dto.TechnicalIndicators.builder().build();
        }

        List<BigDecimal> closes = candles.stream()
                .sorted(Comparator.comparing(InvestChartDto.CandlePoint::getTradingDate).reversed())
                .map(InvestChartDto.CandlePoint::getClose)
                .filter(value -> value != null)
                .toList();

        UsTechnicalIndicatorCalculator.Indicators indicators = UsTechnicalIndicatorCalculator.calculate(closes);
        return InvestAssistantV2Dto.TechnicalIndicators.builder()
                .sma20(indicators.getSma20())
                .sma50(indicators.getSma50())
                .sma200(indicators.getSma200())
                .rsi14(indicators.getRsi14())
                .macd(indicators.getMacd())
                .macdSignal(indicators.getMacdSignal())
                .macdHistogram(indicators.getMacdHistogram())
                .build();
    }

    private boolean hasTechnicalIndicators(InvestAssistantV2Dto.TechnicalIndicators indicators) {
        return indicators != null
                && (indicators.getSma20() != null
                || indicators.getSma50() != null
                || indicators.getSma200() != null
                || indicators.getRsi14() != null
                || indicators.getMacd() != null
                || indicators.getMacdSignal() != null
                || indicators.getMacdHistogram() != null);
    }

    private InvestAssistantV3Dto.AnalysisResponse analyzeUs(String symbol) {
        List<String> limitations = new ArrayList<>();
        List<String> availableSections = new ArrayList<>();

        SecEdgarInvestService.UsProfilePayload profile = null;
        InvestAssistantDto.PriceSnapshot priceSnapshot = null;
        InvestAssistantV2Dto.TechnicalIndicators technicalIndicators = null;
        InvestAssistantV3Dto.PriceRiskSnapshot priceRiskSnapshot = null;
        InvestAssistantV3Dto.RiskAdjustedReturnSnapshot riskAdjustedReturnSnapshot = null;
        InvestAssistantV3Dto.StrategyBacktestSnapshot strategyBacktestSnapshot = null;
        InvestAssistantV3Dto.ScenarioStressSnapshot scenarioStressSnapshot = null;
        List<InvestAssistantV2Dto.NewsIssue> newsIssues = List.of();

        try {
            profile = secEdgarInvestService.getCompanyProfile(symbol);
            availableSections.add("overview");
            availableSections.add("financial_summary");
        } catch (BusinessLogicException ex) {
            limitations.add(InvestProviderIssueMessages.usSecProfileUnavailable());
        }

        if (kisInvestPriceService.isConfigured()) {
            try {
                priceSnapshot = kisInvestPriceService.getPriceSnapshot(InvestMarket.US, symbol);
                if (priceSnapshot != null) {
                    availableSections.add("price_snapshot");
                }
            } catch (BusinessLogicException ex) {
                limitations.add(InvestProviderIssueMessages.usKisQuoteUnavailable());
            }
        } else {
            limitations.add("KIS 앱 키/시크릿 설정 전까지 미국 실시간 현재가는 비어 있습니다.");
        }

        if (kisInvestPriceService.isConfigured()) {
            try {
                List<InvestChartDto.CandlePoint> dailyCandles = getUsDailyCandles(symbol);
                technicalIndicators = buildTechnicalIndicators(dailyCandles);
                if (hasTechnicalIndicators(technicalIndicators)) {
                    availableSections.add("technical_indicators");
                }
                priceRiskSnapshot = InvestPriceRiskCalculator.calculate(dailyCandles);
                if (priceRiskSnapshot != null) {
                    availableSections.add("price_risk");
                }
                riskAdjustedReturnSnapshot = InvestRiskAdjustedReturnCalculator.calculate(dailyCandles);
                if (riskAdjustedReturnSnapshot != null) {
                    availableSections.add("risk_adjusted_return");
                }
                strategyBacktestSnapshot = InvestStrategyBacktestCalculator.calculate(dailyCandles);
                if (strategyBacktestSnapshot != null) {
                    availableSections.add("strategy_backtest");
                }
                scenarioStressSnapshot = InvestScenarioStressCalculator.calculate(dailyCandles);
                if (scenarioStressSnapshot != null) {
                    availableSections.add("scenario_stress");
                }
            } catch (BusinessLogicException ex) {
                limitations.add(InvestProviderIssueMessages.usTechnicalIndicatorsUnavailable());
                limitations.add(InvestProviderIssueMessages.usPriceRiskUnavailable());
                limitations.add(InvestProviderIssueMessages.usRiskAdjustedReturnUnavailable());
                limitations.add(InvestProviderIssueMessages.usStrategyBacktestUnavailable());
                limitations.add(InvestProviderIssueMessages.usScenarioStressUnavailable());
            }
        } else {
            limitations.add("KIS 앱 키/시크릿 설정 전까지 미국 기술지표는 비어 있습니다.");
            limitations.add("KIS 앱 키/시크릿 설정 전까지 미국 가격 리스크 지표는 비어 있습니다.");
            limitations.add("KIS 앱 키/시크릿 설정 전까지 미국 위험 대비 수익 지표는 비어 있습니다.");
            limitations.add("KIS 앱 키/시크릿 설정 전까지 미국 전략 백테스트는 비어 있습니다.");
            limitations.add("KIS 앱 키/시크릿 설정 전까지 미국 손실 시나리오는 비어 있습니다.");
        }

        if (profile == null && priceSnapshot == null && technicalIndicators == null && newsIssues.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "미국 투자 데이터를 확인하지 못했습니다. 종목: " + symbol);
        }

        InvestAssistantDto.FinancialSummary financialSummary = secEdgarInvestService.enrichFinancialSummary(profile, priceSnapshot);
        InvestAssistantV3Dto.DividendSnapshot dividendSnapshot = secEdgarInvestService.enrichDividendSnapshot(profile, priceSnapshot);
        if (dividendSnapshot != null) {
            availableSections.add("dividend_snapshot");
            financialSummary = mergeDividendYield(financialSummary, dividendSnapshot);
        }

        limitations.add("미국 v3 분석은 SEC EDGAR 연간 공시 데이터와 KIS 시장 데이터를 사용합니다.");
        limitations.add("미국 뉴스 감성, 자금 흐름, 옵션 활동, 애널리스트 컨센서스는 아직 연동되지 않았습니다.");

        InvestAssistantV3Dto.EtfProfile etfProfile = buildEtfProfile(
                InvestMarket.US,
                profile == null ? symbol : profile.getCompanyName(),
                profile == null ? null : profile.getOverview());

        InvestAssistantV3Dto.Recommendation recommendation = investOpinionEngine.buildRecommendation(
                InvestMarket.US, financialSummary, priceSnapshot, technicalIndicators, newsIssues, etfProfile, priceRiskSnapshot, riskAdjustedReturnSnapshot, strategyBacktestSnapshot, scenarioStressSnapshot);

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
                .priceRiskSnapshot(priceRiskSnapshot)
                .riskAdjustedReturnSnapshot(riskAdjustedReturnSnapshot)
                .strategyBacktestSnapshot(strategyBacktestSnapshot)
                .scenarioStressSnapshot(scenarioStressSnapshot)
                .sentimentSnapshot(buildSentimentSnapshot(newsIssues))
                .newsIssues(newsIssues)
                .dividendSnapshot(dividendSnapshot)
                .etfProfile(etfProfile)
                .recommendation(recommendation)
                .limitations(limitations)
                .build();
    }

    private Optional<InvestAssistantDto.SymbolCandidate> findKrSymbolCandidate(String symbol) {
        return kisDomesticSymbolDirectoryService.findBySymbol(symbol);
    }

    private boolean isKrEtfOrEtn(InvestAssistantDto.SymbolCandidate candidate) {
        return candidate != null
                && ("ETF".equalsIgnoreCase(candidate.getAssetType()) || "ETN".equalsIgnoreCase(candidate.getAssetType()));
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
            limitations.add("국내 ETF 보완 경로가 활성화되었습니다. 이 ETF 종목은 DART 재무제표를 사용할 수 없습니다.");
            return null;
        }
    }

    private boolean isKrEtfFallbackTarget(BusinessLogicException ex) {
        return ex.getExceptionCode() == ExceptionCode.UPSTREAM_API_ERROR
                || ex.getExceptionCode() == ExceptionCode.INVEST_PROVIDER_NOT_CONFIGURED
                || ex.getExceptionCode() == ExceptionCode.INVEST_SYMBOL_NOT_FOUND
                || ex.getExceptionCode() == ExceptionCode.INVEST_DATA_NOT_FOUND;
    }

    private InvestAssistantV2Dto.AssetOverview buildKrEtfOverview(InvestAssistantDto.SymbolCandidate candidate) {
        return InvestAssistantV2Dto.AssetOverview.builder()
                .source("KIS_MASTER")
                .exchange(candidate.getExchange())
                .currency(candidate.getCurrency())
                .sector("ETF")
                .industry(candidate.getAssetType())
                .description("KIS 종목 디렉터리 메타데이터 기반 국내 ETF 보완 프로필입니다.")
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
                    ? "미국 ETF 프로필은 제공자 설명만으로 추정했습니다."
                    : "국내 ETF 프로필은 전용 시장 데이터 제공자 연동이 추가로 필요합니다.");
            if (overview != null && overview.getExchange() != null) {
                highlights.add(overview.getExchange() + " 상장 종목입니다.");
            }
        }

        return InvestAssistantV3Dto.EtfProfile.builder()
                .etf(etf)
                .summary(etf
                        ? "ETF형 자산으로 감지되었습니다. 구성종목, 순자산, 보수율, 분배금 데이터는 아직 연동되지 않았습니다."
                        : "이 자산에는 개별 종목형 분석을 적용하고 있습니다.")
                .highlights(highlights)
                .build();
    }
}
