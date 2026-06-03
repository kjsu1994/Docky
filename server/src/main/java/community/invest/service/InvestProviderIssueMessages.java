package community.invest.service;

final class InvestProviderIssueMessages {

    private static final String GENERIC_PROVIDER_UNAVAILABLE = "제공자 응답을 현재 사용할 수 없습니다.";

    private InvestProviderIssueMessages() {
    }

    static String krKisQuoteUnavailable() {
        return "국내 KIS 현재가 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String krKisQuoteUnexpected() {
        return "국내 KIS 현재가 이슈: 예상하지 못한 제공자 오류";
    }

    static String krDartFinancialsUnavailable() {
        return "국내 DART 재무제표 제공자 이슈: 현재 응답을 사용할 수 없어 가능한 시장 데이터로 분석을 계속합니다.";
    }

    static String krDartFinancialsMissing() {
        return "국내 DART 재무제표 데이터가 이 종목에서 확인되지 않아 가능한 시장 데이터로 분석을 계속합니다.";
    }

    static String krNewsUnavailable() {
        return "국내 뉴스 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String krTechnicalIndicatorsUnavailable() {
        return "국내 기술지표 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String krPriceRiskUnavailable() {
        return "국내 가격 리스크 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String krRiskAdjustedReturnUnavailable() {
        return "국내 위험 대비 수익 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String krStrategyBacktestUnavailable() {
        return "국내 전략 백테스트 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String krScenarioStressUnavailable() {
        return "국내 손실 시나리오 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String usSecProfileUnavailable() {
        return "미국 SEC 재무/개요 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String usKisQuoteUnavailable() {
        return "미국 KIS 현재가 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String usTechnicalIndicatorsUnavailable() {
        return "미국 기술지표 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String usPriceRiskUnavailable() {
        return "미국 가격 리스크 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String usRiskAdjustedReturnUnavailable() {
        return "미국 위험 대비 수익 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String usStrategyBacktestUnavailable() {
        return "미국 전략 백테스트 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }

    static String usScenarioStressUnavailable() {
        return "미국 손실 시나리오 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
    }
}
