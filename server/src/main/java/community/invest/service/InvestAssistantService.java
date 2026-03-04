package community.invest.service;

import community.exception.BusinessLogicException;
import community.invest.dto.InvestAssistantDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class InvestAssistantService {

    private final DartFinancialStatementService dartFinancialStatementService;
    private final SecEdgarInvestService secEdgarInvestService;
    private final KisInvestPriceService kisInvestPriceService;
    private final InvestOpinionEngine investOpinionEngine;

    public InvestAssistantDto.AnalysisResponse analyze(String marketValue, String symbol) {
        InvestMarket market = InvestMarket.from(marketValue);
        List<String> limitations = new ArrayList<>();

        if (market == InvestMarket.KR) {
            DartFinancialStatementService.DartAnalysisResult result = dartFinancialStatementService.getLatestAnnualSummary(symbol);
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

            return InvestAssistantDto.AnalysisResponse.builder()
                    .market(market.name())
                    .symbol(symbol)
                    .companyName(result.getCompanyName())
                    .priceSnapshot(priceSnapshot)
                    .financialSummary(result.getSummary())
                    .opinion(investOpinionEngine.buildOpinion(market, result.getSummary()))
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
            throw new BusinessLogicException(community.exception.ExceptionCode.INVEST_DATA_NOT_FOUND,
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
}
