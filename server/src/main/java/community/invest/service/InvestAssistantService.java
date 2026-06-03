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
            Optional<InvestAssistantDto.SymbolCandidate> krSymbolCandidate = findKrSymbolCandidate(symbol);
            Optional<InvestAssistantDto.SymbolCandidate> krEtfCandidate = krSymbolCandidate.filter(this::isKrEtfOrEtn);
            DartFinancialStatementService.DartAnalysisResult result = resolveKrDartResult(symbol, krSymbolCandidate, limitations);

            InvestAssistantDto.PriceSnapshot priceSnapshot = null;
            if (kisInvestPriceService.isConfigured()) {
                try {
                    priceSnapshot = kisInvestPriceService.getPriceSnapshot(market, symbol);
                } catch (BusinessLogicException ex) {
                    limitations.add(InvestProviderIssueMessages.krKisQuoteUnavailable());
                } catch (Exception ex) {
                    limitations.add(InvestProviderIssueMessages.krKisQuoteUnexpected());
                }
            }

            limitations.add("국내 분석은 DART 연간 재무제표를 기초 데이터로 사용합니다.");
            limitations.add(kisInvestPriceService.isConfigured()
                    ? (priceSnapshot != null
                    ? "국내 현재가 스냅샷은 한국투자증권 Open API를 사용합니다."
                    : "해당 종목의 국내 현재가 스냅샷을 한국투자증권 Open API에서 확인하지 못했습니다.")
                    : "KIS 앱 키/시크릿 설정 전까지 국내 현재가 스냅샷은 비어 있습니다.");
            limitations.add("국내 기술지표와 이슈 점수는 아직 연동되지 않았습니다.");
            if (krEtfCandidate.isPresent()) {
                limitations.add("국내 ETF 프로필은 KIS 종목 디렉터리와 현재가 데이터만 사용합니다.");
            }

            InvestAssistantDto.FinancialSummary summary = result == null ? null : result.getSummary();
            String companyName = result != null
                    ? result.getCompanyName()
                    : krSymbolCandidate.map(InvestAssistantDto.SymbolCandidate::getCompanyName).orElse(symbol);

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
            limitations.add(InvestProviderIssueMessages.usSecProfileUnavailable());
        }
        if (kisInvestPriceService.isConfigured()) {
            try {
                kisPriceSnapshot = kisInvestPriceService.getPriceSnapshot(market, symbol);
            } catch (BusinessLogicException ex) {
                limitations.add(InvestProviderIssueMessages.usKisQuoteUnavailable());
            }
        }

        if (profile == null && kisPriceSnapshot == null) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "미국 투자 데이터를 확인하지 못했습니다. 종목: " + symbol);
        }

        InvestAssistantDto.FinancialSummary financialSummary = secEdgarInvestService.enrichFinancialSummary(profile, kisPriceSnapshot);
        limitations.add(kisInvestPriceService.isConfigured()
                ? (kisPriceSnapshot != null
                ? "미국 현재가 스냅샷은 한국투자증권 Open API를 사용합니다."
                : "해당 종목의 미국 현재가 스냅샷을 한국투자증권 Open API에서 확인하지 못했습니다.")
                : "KIS 앱 키/시크릿 설정 전까지 미국 현재가 스냅샷은 비어 있습니다.");
        limitations.add("미국 분석은 SEC EDGAR 연간 공시 데이터를 기초 데이터로 사용합니다.");
        limitations.add("미국 뉴스 감성, 장중 호가 깊이, 애널리스트 추정치는 아직 연동되지 않았습니다.");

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
            limitations.add("국내 ETF 보완 경로가 활성화되었습니다. 이 ETF 종목은 DART 재무제표를 사용할 수 없습니다.");
            return null;
        }
    }

    private Optional<InvestAssistantDto.SymbolCandidate> findKrSymbolCandidate(String symbol) {
        return kisDomesticSymbolDirectoryService.findBySymbol(symbol);
    }

    private boolean isKrEtfOrEtn(InvestAssistantDto.SymbolCandidate candidate) {
        return candidate != null
                && ("ETF".equalsIgnoreCase(candidate.getAssetType()) || "ETN".equalsIgnoreCase(candidate.getAssetType()));
    }

    private boolean isKrEtfFallbackTarget(BusinessLogicException ex) {
        return ex.getExceptionCode() == ExceptionCode.UPSTREAM_API_ERROR
                || ex.getExceptionCode() == ExceptionCode.INVEST_PROVIDER_NOT_CONFIGURED
                || ex.getExceptionCode() == ExceptionCode.INVEST_SYMBOL_NOT_FOUND
                || ex.getExceptionCode() == ExceptionCode.INVEST_DATA_NOT_FOUND;
    }
}
