package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class InvestAssistantV2Service {

    private final DartFinancialStatementService dartFinancialStatementService;
    private final SecEdgarInvestService secEdgarInvestService;
    private final KisInvestPriceService kisInvestPriceService;
    private final KisDomesticSymbolDirectoryService kisDomesticSymbolDirectoryService;
    private final KrInvestNewsService krInvestNewsService;
    private final InvestOpinionEngine investOpinionEngine;

    public InvestAssistantV2Dto.AnalysisResponse analyze(String marketValue, String symbol) {
        InvestMarket market = InvestMarket.from(marketValue);
        List<String> limitations = new ArrayList<>();

        if (market == InvestMarket.KR) {
            Optional<InvestAssistantDto.SymbolCandidate> krEtfCandidate = findKrEtfCandidate(symbol);
            DartFinancialStatementService.DartAnalysisResult result = resolveKrDartResult(symbol, krEtfCandidate, limitations);
            InvestAssistantDto.FinancialSummary summary = result == null ? null : result.getSummary();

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

            limitations.add("KR v2 uses DART annual financial summary and Naver news search results.");
            limitations.add(kisInvestPriceService.isConfigured()
                    ? (priceSnapshot != null
                    ? "KR price snapshot uses Korea Investment Open API."
                    : "KR price snapshot could not be resolved from Korea Investment Open API for this symbol.")
                    : "KR price snapshot is empty until KIS app key/app secret are configured.");
            limitations.add("KR technical indicators still need a historical market-data provider.");
            if (krEtfCandidate.isPresent()) {
                limitations.add("KR ETF overview/quote fallback is active; ETF holdings and DART-style fundamentals are not integrated yet.");
            }

            String companyName = result != null
                    ? result.getCompanyName()
                    : krEtfCandidate.map(InvestAssistantDto.SymbolCandidate::getCompanyName).orElse(symbol);
            InvestAssistantV2Dto.AssetOverview overview = krEtfCandidate.map(this::buildKrEtfOverview).orElse(null);
            List<InvestAssistantV2Dto.NewsIssue> newsIssues = result == null
                    ? List.of()
                    : krInvestNewsService.getNewsIssues(result.getCompanyName());

            return InvestAssistantV2Dto.AnalysisResponse.builder()
                    .market(market.name())
                    .symbol(symbol)
                    .companyName(companyName)
                    .overview(overview)
                    .priceSnapshot(priceSnapshot)
                    .financialSummary(summary)
                    .technicalIndicators(null)
                    .newsIssues(newsIssues)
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
                .opinion(investOpinionEngine.buildOpinion(market, financialSummary))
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
}
