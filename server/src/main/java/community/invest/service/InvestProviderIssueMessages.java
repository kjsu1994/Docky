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

    static String krNewsUnavailable() {
        return "국내 뉴스 제공자 이슈: " + GENERIC_PROVIDER_UNAVAILABLE;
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
}
