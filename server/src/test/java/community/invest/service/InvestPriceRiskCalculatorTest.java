package community.invest.service;

import community.invest.dto.InvestAssistantV3Dto;
import community.invest.dto.InvestChartDto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InvestPriceRiskCalculatorTest {

    @Test
    void calculatesVolatilityDrawdownAndTrailingReturnsFromDailyCandles() {
        List<InvestChartDto.CandlePoint> candles = new ArrayList<>();
        LocalDate start = LocalDate.of(2025, 1, 2);
        for (int index = 0; index < 260; index += 1) {
            candles.add(candle(start.plusDays(index), BigDecimal.valueOf(100 + index)));
        }

        InvestAssistantV3Dto.PriceRiskSnapshot snapshot = InvestPriceRiskCalculator.calculate(candles);

        assertNotNull(snapshot);
        assertEquals(260, snapshot.getTradingDays());
        assertTrue(snapshot.getTrailingReturn1y().compareTo(BigDecimal.ZERO) > 0);
        assertEquals(0, snapshot.getMaxDrawdown().compareTo(BigDecimal.ZERO));
        assertTrue(snapshot.getRiskScore() >= 70);
        assertEquals("LOW", snapshot.getRiskLabel());
    }

    @Test
    void marksLargeDrawdownPathAsHighRisk() {
        List<BigDecimal> closes = List.of(
                BigDecimal.valueOf(100),
                BigDecimal.valueOf(128),
                BigDecimal.valueOf(62),
                BigDecimal.valueOf(58),
                BigDecimal.valueOf(68),
                BigDecimal.valueOf(66));
        LocalDate start = LocalDate.of(2025, 1, 2);
        List<InvestChartDto.CandlePoint> candles = new ArrayList<>();
        for (int index = 0; index < closes.size(); index += 1) {
            candles.add(candle(start.plusDays(index), closes.get(index)));
        }

        InvestAssistantV3Dto.PriceRiskSnapshot snapshot = InvestPriceRiskCalculator.calculate(candles);

        assertNotNull(snapshot);
        assertTrue(snapshot.getMaxDrawdown().compareTo(BigDecimal.valueOf(-50)) <= 0);
        assertTrue(snapshot.getAnnualizedVolatility().compareTo(BigDecimal.valueOf(55)) >= 0);
        assertEquals("HIGH", snapshot.getRiskLabel());
        assertTrue(snapshot.getNotes().stream().anyMatch(item -> item.contains("최대 낙폭")));
    }

    private InvestChartDto.CandlePoint candle(LocalDate date, BigDecimal close) {
        return InvestChartDto.CandlePoint.builder()
                .tradingDate(date.toString())
                .open(close)
                .high(close)
                .low(close)
                .close(close)
                .volume(BigDecimal.valueOf(1000))
                .build();
    }
}
