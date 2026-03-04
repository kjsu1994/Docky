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
    private final SecEdgarInvestService secEdgarInvestService;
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

        SecEdgarInvestService.UsProfilePayload profile = null;
        InvestAssistantDto.PriceSnapshot kisPriceSnapshot = null;
        InvestAssistantV2Dto.TechnicalIndicators technicalIndicators = null;
        List<InvestAssistantV2Dto.NewsIssue> newsIssues = List.of();

        try {
            profile = secEdgarInvestService.getCompanyProfile(symbol);
        } catch (BusinessLogicException ex) {
            limitations.add("US SEC fundamentals/overview provider issue: " + ex.getMessage());
        }
        if (kisInvestPriceService.isConfigured()) {
            try {
                kisPriceSnapshot = kisInvestPriceService.getPriceSnapshot(market, symbol);
            } catch (BusinessLogicException ex) {
                limitations.add("US KIS quote issue: " + ex.getMessage());
            }
        }
        try {
            technicalIndicators = secEdgarInvestService.getTechnicalIndicators(symbol);
        } catch (BusinessLogicException ex) {
            limitations.add("US technical-indicator provider issue: " + ex.getMessage());
        }

        if (profile == null && kisPriceSnapshot == null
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

        InvestAssistantDto.FinancialSummary financialSummary = secEdgarInvestService.enrichFinancialSummary(profile, kisPriceSnapshot);
        limitations.add(kisInvestPriceService.isConfigured()
                ? (kisPriceSnapshot != null
                    ? "US price snapshot uses Korea Investment Open API, while fundamentals use SEC EDGAR."
                    : "US price snapshot could not be resolved from Korea Investment Open API for this symbol.")
                : "US price snapshot is empty until KIS app key/app secret are configured.");
        limitations.add("US v2 uses SEC EDGAR annual filing data and KIS daily candles.");
        limitations.add("US news sentiment and analyst estimates are not integrated yet.");

        return InvestAssistantV2Dto.AnalysisResponse.builder()
                .market(market.name())
                .symbol(symbol)
                .companyName(profile != null ? profile.getCompanyName() : symbol)
                .overview(profile == null ? null : profile.getOverview())
                .priceSnapshot(kisPriceSnapshot)
                .financialSummary(financialSummary)
                .technicalIndicators(technicalIndicators)
                .newsIssues(newsIssues)
                .comparisons(comparisons)
                .opinion(investOpinionEngine.buildOpinion(market, financialSummary))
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
        InvestAssistantDto.PriceSnapshot priceSnapshot = null;
        if (kisInvestPriceService.isConfigured()) {
            priceSnapshot = kisInvestPriceService.getPriceSnapshot(InvestMarket.US, symbol);
        }
        return secEdgarInvestService.getComparisonItem(symbol, priceSnapshot, investOpinionEngine);
    }
}
