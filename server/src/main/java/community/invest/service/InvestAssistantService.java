package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.dto.InvestAssistantDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class InvestAssistantService {

    private final DartFinancialStatementService dartFinancialStatementService;
    private final SecEdgarInvestService secEdgarInvestService;
    private final KisInvestPriceService kisInvestPriceService;
    private final KisDomesticSymbolDirectoryService kisDomesticSymbolDirectoryService;
    private final InvestOpinionEngine investOpinionEngine;

    public InvestAssistantDto.AnalysisResponse analyze(String marketValue, String symbol) {
        InvestMarket market = InvestMarket.from(marketValue);
        List<String> limitations = new ArrayList<>();

        if (market == InvestMarket.KR) {
            Optional<InvestAssistantDto.SymbolCandidate> krEtfCandidate = findKrEtfCandidate(symbol);
            DartFinancialStatementService.DartAnalysisResult result = resolveKrDartResult(symbol, krEtfCandidate, limitations);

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

            limitations.add("KR analysis uses annual DART financial statements for fundamentals.");
            limitations.add(kisInvestPriceService.isConfigured()
                    ? (priceSnapshot != null
                    ? "KR price snapshot uses Korea Investment Open API."
                    : "KR price snapshot could not be resolved from Korea Investment Open API for this symbol.")
                    : "KR price snapshot is empty until KIS app key/app secret are configured.");
            limitations.add("KR technical indicators and issue scoring are not integrated yet.");
            if (krEtfCandidate.isPresent()) {
                limitations.add("KR ETF profile is using KIS symbol directory and quote data only.");
            }

            InvestAssistantDto.FinancialSummary summary = result == null ? null : result.getSummary();
            String companyName = result != null
                    ? result.getCompanyName()
                    : krEtfCandidate.map(InvestAssistantDto.SymbolCandidate::getCompanyName).orElse(symbol);

            return InvestAssistantDto.AnalysisResponse.builder()
                    .market(market.name())
                    .symbol(symbol)
                    .companyName(companyName)
                    .priceSnapshot(priceSnapshot)
                    .financialSummary(summary)
                    .opinion(investOpinionEngine.buildOpinion(market, summary))
                    .limitations(limitations)
                    .build();
        }

        SecEdgarInvestService.UsProfilePayload profile = null;
        InvestAssistantDto.PriceSnapshot kisPriceSnapshot = null;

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

        if (profile == null && kisPriceSnapshot == null) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "No US invest data could be resolved for symbol: " + symbol);
        }

        InvestAssistantDto.FinancialSummary financialSummary = secEdgarInvestService.enrichFinancialSummary(profile, kisPriceSnapshot);
        limitations.add(kisInvestPriceService.isConfigured()
                ? (kisPriceSnapshot != null
                ? "US price snapshot uses Korea Investment Open API."
                : "US price snapshot could not be resolved from Korea Investment Open API for this symbol.")
                : "US price snapshot is empty until KIS app key/app secret are configured.");
        limitations.add("US analysis uses SEC EDGAR annual filing data for fundamentals.");
        limitations.add("US news sentiment, intraday depth, and analyst revisions are not integrated yet.");

        return InvestAssistantDto.AnalysisResponse.builder()
                .market(market.name())
                .symbol(symbol)
                .companyName(profile != null ? profile.getCompanyName() : symbol)
                .priceSnapshot(kisPriceSnapshot)
                .financialSummary(financialSummary)
                .opinion(investOpinionEngine.buildOpinion(market, financialSummary))
                .limitations(limitations)
                .build();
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

    private Optional<InvestAssistantDto.SymbolCandidate> findKrEtfCandidate(String symbol) {
        return kisDomesticSymbolDirectoryService.findBySymbol(symbol)
                .filter(item -> "ETF".equalsIgnoreCase(item.getAssetType()) || "ETN".equalsIgnoreCase(item.getAssetType()));
    }

    private boolean isKrEtfFallbackTarget(BusinessLogicException ex) {
        return ex.getExceptionCode() == ExceptionCode.INVEST_SYMBOL_NOT_FOUND
                || ex.getExceptionCode() == ExceptionCode.INVEST_DATA_NOT_FOUND;
    }
}
