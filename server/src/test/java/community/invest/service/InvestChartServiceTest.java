package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestChartDto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InvestChartServiceTest {

    private final InvestChartService service = new InvestChartService(null);

    @Test
    void aggregatesDailyCandlesIntoWeeklyBuckets() {
        List<InvestChartDto.CandlePoint> points = List.of(
                candle("2026-03-02", "100", "110", "95", "108", "1000"),
                candle("2026-03-03", "108", "112", "104", "111", "1500"),
                candle("2026-03-04", "111", "115", "109", "114", "2000"),
                candle("2026-03-09", "115", "118", "113", "117", "1300")
        );

        List<InvestChartDto.CandlePoint> weekly = service.aggregate(points, InvestChartService.ChartInterval.WEEK);

        assertEquals(2, weekly.size());
        assertEquals("2026-03-02", weekly.get(0).getTradingDate());
        assertEquals(new BigDecimal("100"), weekly.get(0).getOpen());
        assertEquals(new BigDecimal("115"), weekly.get(0).getHigh());
        assertEquals(new BigDecimal("95"), weekly.get(0).getLow());
        assertEquals(new BigDecimal("114"), weekly.get(0).getClose());
    }

    @Test
    void aggregatesDailyCandlesIntoMonthlyBuckets() {
        List<InvestChartDto.CandlePoint> points = List.of(
                candle("2026-02-26", "90", "95", "88", "94", "900"),
                candle("2026-02-27", "94", "96", "92", "95", "1200"),
                candle("2026-03-03", "95", "98", "93", "97", "1500")
        );

        List<InvestChartDto.CandlePoint> monthly = service.aggregate(points, InvestChartService.ChartInterval.MONTH);

        assertEquals(2, monthly.size());
        assertEquals("2026-02-01", monthly.get(0).getTradingDate());
        assertEquals(new BigDecimal("90"), monthly.get(0).getOpen());
        assertEquals(new BigDecimal("96"), monthly.get(0).getHigh());
        assertEquals(new BigDecimal("88"), monthly.get(0).getLow());
        assertEquals(new BigDecimal("95"), monthly.get(0).getClose());
    }

    @Test
    void usesKisUsDailyHistoryWhenAvailable() {
        KisInvestPriceService kis = mock(KisInvestPriceService.class);
        InvestChartService chartService = new InvestChartService(kis);

        when(kis.getOverseasDailyCandles(org.mockito.ArgumentMatchers.eq("AAPL"), any(LocalDate.class)))
                .thenReturn(List.of(
                        candle("2026-03-02", "208.50", "211.00", "207.90", "210.12", "1000"),
                        candle("2026-03-03", "210.12", "212.40", "209.20", "211.85", "1200")
                ));

        InvestChartDto.ChartResponse response = chartService.getChart("US", "AAPL", "DAY");

        assertEquals("KIS", response.getSource());
        assertEquals(2, response.getPoints().size());
        assertEquals(new BigDecimal("211.85"), response.getPoints().get(1).getClose());
        assertNotNull(response.getLimitations());
    }

    @Test
    void fallsBackToUsSnapshotWhenKisDailyHistoryIsEmpty() {
        KisInvestPriceService kis = mock(KisInvestPriceService.class);
        InvestChartService chartService = new InvestChartService(kis);

        when(kis.getOverseasDailyCandles(org.mockito.ArgumentMatchers.eq("AAPL"), any(LocalDate.class)))
                .thenReturn(List.of());
        when(kis.getPriceSnapshot(InvestMarket.US, "AAPL"))
                .thenReturn(InvestAssistantDto.PriceSnapshot.builder()
                        .source("KIS")
                        .asOfDate("2026-03-03")
                        .price(new BigDecimal("210.12"))
                        .open(new BigDecimal("208.50"))
                        .high(new BigDecimal("211.00"))
                        .low(new BigDecimal("207.90"))
                        .volume(new BigDecimal("1000"))
                        .build());

        InvestChartDto.ChartResponse response = chartService.getChart("US", "AAPL", "DAY");

        assertEquals("KIS_SNAPSHOT_FALLBACK", response.getSource());
        assertEquals(1, response.getPoints().size());
        assertEquals(new BigDecimal("210.12"), response.getPoints().get(0).getClose());
        assertNotNull(response.getLimitations());
    }

    @Test
    void throwsNotFoundWhenKisUsHistoryAndSnapshotAreBothMissing() {
        KisInvestPriceService kis = mock(KisInvestPriceService.class);
        InvestChartService chartService = new InvestChartService(kis);

        when(kis.getOverseasDailyCandles(org.mockito.ArgumentMatchers.eq("AAPL"), any(LocalDate.class)))
                .thenReturn(List.of());
        when(kis.getPriceSnapshot(InvestMarket.US, "AAPL"))
                .thenThrow(new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND, "no snapshot"));

        BusinessLogicException ex = org.junit.jupiter.api.Assertions.assertThrows(
                BusinessLogicException.class,
                () -> chartService.getChart("US", "AAPL", "DAY")
        );

        assertEquals(ExceptionCode.INVEST_DATA_NOT_FOUND, ex.getExceptionCode());
    }

    @Test
    void requestsLongerLookbackForWeeklyAndMonthlyCharts() {
        KisInvestPriceService kis = mock(KisInvestPriceService.class);
        InvestChartService chartService = new InvestChartService(kis);
        when(kis.getDomesticDailyCandles(org.mockito.ArgumentMatchers.eq("005930"), any(LocalDate.class)))
                .thenReturn(List.of(
                        candle("2026-03-02", "100", "110", "95", "108", "1000"),
                        candle("2026-03-03", "108", "112", "104", "111", "1500")
                ));

        chartService.getChart("KR", "005930", "WEEK");
        org.mockito.Mockito.verify(kis).getDomesticDailyCandles(
                org.mockito.ArgumentMatchers.eq("005930"),
                org.mockito.ArgumentMatchers.argThat(date -> date != null && !date.isAfter(LocalDate.now().minusYears(3)))
        );

        chartService.getChart("KR", "005930", "MONTH");
        org.mockito.Mockito.verify(kis).getDomesticDailyCandles(
                org.mockito.ArgumentMatchers.eq("005930"),
                org.mockito.ArgumentMatchers.argThat(date -> date != null && !date.isAfter(LocalDate.now().minusYears(10)))
        );
    }

    private InvestChartDto.CandlePoint candle(String date, String open, String high, String low, String close, String volume) {
        return InvestChartDto.CandlePoint.builder()
                .tradingDate(date)
                .open(new BigDecimal(open))
                .high(new BigDecimal(high))
                .low(new BigDecimal(low))
                .close(new BigDecimal(close))
                .volume(new BigDecimal(volume))
                .build();
    }
}
