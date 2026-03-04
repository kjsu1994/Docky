package community.invest.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class KisDomesticSymbolDirectoryServiceTest {

    private final KisDomesticSymbolDirectoryService service = new KisDomesticSymbolDirectoryService();

    @Test
    void classifiesKrEtfBrandNameAsEtfEvenWithoutLiteralEtfToken() {
        assertEquals("ETF", service.classifyAssetType("ACE 미국500데일리타겟커버드콜(합성)"));
        assertEquals("ETF", service.classifyAssetType("KODEX 200"));
        assertEquals("ETF", service.classifyAssetType("TIGER 미국S&P500"));
    }

    @Test
    void keepsGeneralKrEquityAsEquity() {
        assertEquals("EQUITY", service.classifyAssetType("삼성전자"));
    }
}
