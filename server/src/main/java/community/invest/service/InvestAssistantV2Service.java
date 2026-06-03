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
            Optional<InvestAssistantDto.SymbolCandidate> krSymbolCandidate = findKrSymbolCandidate(symbol);
            Optional<InvestAssistantDto.SymbolCandidate> krEtfCandidate = krSymbolCandidate.filter(this::isKrEtfOrEtn);
            DartFinancialStatementService.DartAnalysisResult result = resolveKrDartResult(symbol, krSymbolCandidate, limitations);
            InvestAssistantDto.FinancialSummary summary = result == null ? null : result.getSummary();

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

            limitations.add("국내 v2 분석은 DART 연간 재무 요약과 네이버 뉴스 검색 결과를 사용합니다.");
            limitations.add(kisInvestPriceService.isConfigured()
                    ? (priceSnapshot != null
                    ? "국내 현재가 스냅샷은 한국투자증권 Open API를 사용합니다."
                    : "해당 종목의 국내 현재가 스냅샷을 한국투자증권 Open API에서 확인하지 못했습니다.")
                    : "KIS 앱 키/시크릿 설정 전까지 국내 현재가 스냅샷은 비어 있습니다.");
            limitations.add("국내 기술지표는 아직 시세 이력 제공자 연동이 필요합니다.");
            if (krEtfCandidate.isPresent()) {
                limitations.add("국내 ETF 개요/현재가 보완 경로가 활성화되었습니다. ETF 구성종목과 DART형 재무 데이터는 아직 연동되지 않았습니다.");
            }

            String companyName = result != null
                    ? result.getCompanyName()
                    : krSymbolCandidate.map(InvestAssistantDto.SymbolCandidate::getCompanyName).orElse(symbol);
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
            limitations.add(InvestProviderIssueMessages.usSecProfileUnavailable());
        }
        if (kisInvestPriceService.isConfigured()) {
            try {
                kisPriceSnapshot = kisInvestPriceService.getPriceSnapshot(market, symbol);
            } catch (BusinessLogicException ex) {
                limitations.add(InvestProviderIssueMessages.usKisQuoteUnavailable());
            }
        }
        try {
            technicalIndicators = secEdgarInvestService.getTechnicalIndicators(symbol);
        } catch (BusinessLogicException ex) {
            limitations.add(InvestProviderIssueMessages.usTechnicalIndicatorsUnavailable());
        }

        if (profile == null && kisPriceSnapshot == null
                && technicalIndicators == null && newsIssues.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "미국 투자 데이터를 확인하지 못했습니다. 종목: " + symbol);
        }

        InvestAssistantDto.FinancialSummary financialSummary = secEdgarInvestService.enrichFinancialSummary(profile, kisPriceSnapshot);
        limitations.add(kisInvestPriceService.isConfigured()
                ? (kisPriceSnapshot != null
                ? "미국 현재가 스냅샷은 한국투자증권 Open API를 사용하고, 재무 데이터는 SEC EDGAR를 사용합니다."
                : "해당 종목의 미국 현재가 스냅샷을 한국투자증권 Open API에서 확인하지 못했습니다.")
                : "KIS 앱 키/시크릿 설정 전까지 미국 현재가 스냅샷은 비어 있습니다.");
        limitations.add("미국 v2 분석은 SEC EDGAR 연간 공시 데이터와 KIS 일봉 캔들을 사용합니다.");
        limitations.add("미국 뉴스 감성과 애널리스트 추정치는 아직 연동되지 않았습니다.");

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
}
