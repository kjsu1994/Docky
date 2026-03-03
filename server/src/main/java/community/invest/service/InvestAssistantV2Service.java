package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class InvestAssistantV2Service {

    private static final int MAX_COMPARE_SYMBOLS = 3;

    private final DartFinancialStatementService dartFinancialStatementService;
    private final AlphaVantageInvestService alphaVantageInvestService;
    private final KisInvestPriceService kisInvestPriceService;
    private final KrInvestNewsService krInvestNewsService;
    private final InvestOpinionEngine investOpinionEngine;

    public InvestAssistantV2Dto.AnalysisResponse analyze(String marketValue, String symbol, List<String> compareSymbols) {
        InvestMarket market = InvestMarket.from(marketValue);
        List<String> limitations = new ArrayList<>();

        if (market == InvestMarket.KR) {
            DartFinancialStatementService.DartAnalysisResult result = dartFinancialStatementService.getLatestAnnualSummary(symbol);
            InvestAssistantDto.FinancialSummary summary = result.getSummary();
            InvestAssistantDto.PriceSnapshot priceSnapshot = null;
            if (kisInvestPriceService.isConfigured()) {
                try {
                    priceSnapshot = kisInvestPriceService.getPriceSnapshot(market, symbol);
                } catch (BusinessLogicException ex) {
                    limitations.add("KR KIS quote issue: " + ex.getMessage());
                } catch (Exception ex) {
                    limitations.add("KR KIS quote issue: unexpected provider error");
                }
            }
            List<InvestAssistantV2Dto.ComparisonItem> comparisons = new ArrayList<>();
            for (String compareSymbol : sanitizeCompareSymbols(symbol, compareSymbols)) {
                try {
                    comparisons.add(buildKrComparison(compareSymbol));
                } catch (BusinessLogicException ex) {
                    limitations.add("KR comparison skipped for " + compareSymbol + ": " + ex.getMessage());
                } catch (Exception ex) {
                    limitations.add("KR comparison skipped for " + compareSymbol + ": unexpected provider error");
                }
            }

            limitations.add("KR v2 uses DART annual financial summary and Naver news search results.");
            limitations.add(kisInvestPriceService.isConfigured()
                    ? (priceSnapshot != null
                        ? "KR price snapshot uses Korea Investment Open API."
                        : "KR price snapshot could not be resolved from Korea Investment Open API for this symbol.")
                    : "KR price snapshot is empty until KIS app key/app secret are configured.");
            limitations.add("KR technical indicators still need a historical market-data provider.");

            return InvestAssistantV2Dto.AnalysisResponse.builder()
                    .market(market.name())
                    .symbol(symbol)
                    .companyName(result.getCompanyName())
                    .overview(null)
                    .priceSnapshot(priceSnapshot)
                    .financialSummary(summary)
                    .technicalIndicators(null)
                    .newsIssues(krInvestNewsService.getNewsIssues(result.getCompanyName()))
                    .comparisons(comparisons)
                    .opinion(investOpinionEngine.buildOpinion(market, summary))
                    .limitations(limitations)
                    .build();
        }

        AlphaVantageInvestService.UsProfilePayload profile = null;
        InvestAssistantDto.PriceSnapshot alphaPriceSnapshot = null;
        InvestAssistantDto.PriceSnapshot kisPriceSnapshot = null;
        InvestAssistantV2Dto.TechnicalIndicators technicalIndicators = null;
        List<InvestAssistantV2Dto.NewsIssue> newsIssues = List.of();

        try {
            profile = alphaVantageInvestService.getCompanyProfile(symbol);
        } catch (BusinessLogicException ex) {
            limitations.add("US overview/fundamentals provider issue: " + ex.getMessage());
        }
        try {
            alphaPriceSnapshot = alphaVantageInvestService.getPriceSnapshot(symbol);
        } catch (BusinessLogicException ex) {
            limitations.add("US Alpha Vantage quote issue: " + ex.getMessage());
        }
        if (kisInvestPriceService.isConfigured()) {
            try {
                kisPriceSnapshot = kisInvestPriceService.getPriceSnapshot(market, symbol);
            } catch (BusinessLogicException ex) {
                limitations.add("US KIS quote issue: " + ex.getMessage());
            }
        }
        try {
            technicalIndicators = alphaVantageInvestService.getTechnicalIndicators(symbol);
        } catch (BusinessLogicException ex) {
            limitations.add("US technical-indicator provider issue: " + ex.getMessage());
        }
        try {
            newsIssues = alphaVantageInvestService.getNewsIssues(symbol);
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

        limitations.add(kisInvestPriceService.isConfigured()
                ? (kisPriceSnapshot != null
                    ? "US price snapshot uses Korea Investment Open API, while overview/news/indicators use Alpha Vantage."
                    : "US price snapshot fell back because KIS overseas quote lookup did not resolve this symbol.")
                : "US price snapshot falls back to Alpha Vantage until KIS app key/app secret are configured.");
        limitations.add("Provider rate limits can affect burst traffic; server caching and fallback tiers are the next step.");
        limitations.add("ETF holdings, analyst estimates, and earnings-calendar signals are not integrated yet.");

        return InvestAssistantV2Dto.AnalysisResponse.builder()
                .market(market.name())
                .symbol(symbol)
                .companyName(profile != null ? profile.getCompanyName() : symbol)
                .overview(profile == null ? null : profile.getOverview())
                .priceSnapshot(kisPriceSnapshot != null ? kisPriceSnapshot : alphaPriceSnapshot)
                .financialSummary(profile == null ? null : profile.getFinancialSummary())
                .technicalIndicators(technicalIndicators)
                .newsIssues(newsIssues)
                .comparisons(comparisons)
                .opinion(investOpinionEngine.buildOpinion(market, profile == null ? null : profile.getFinancialSummary()))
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
            try {
                priceSnapshot = kisInvestPriceService.getPriceSnapshot(InvestMarket.KR, symbol);
            } catch (BusinessLogicException ex) {
                priceSnapshot = null;
            }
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
    }
}
