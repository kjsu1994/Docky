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

class InvestStrategyBacktestCalculatorTest {

    @Test
    void calculatesTrendFilterBacktestForRisingPricePath() {
        List<InvestChartDto.CandlePoint> candles = new ArrayList<>();
        LocalDate start = LocalDate.of(2025, 1, 2);
        for (int index = 0; index < 160; index += 1) {
            candles.add(candle(start.plusDays(index), BigDecimal.valueOf(100 + index)));
        }

        InvestAssistantV3Dto.StrategyBacktestSnapshot snapshot = InvestStrategyBacktestCalculator.calculate(candles);

        assertNotNull(snapshot);
        assertEquals("SMA20/SMA60 추세 필터", snapshot.getStrategyName());
        assertTrue(snapshot.getStrategyReturn().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(snapshot.getExposurePercent().compareTo(BigDecimal.valueOf(50)) > 0);
        assertTrue(snapshot.getTradeCount() >= 1);
    }

    @Test
    void marksTrendFilterAsDefensiveWhenDrawdownIsReduced() {
        List<InvestChartDto.CandlePoint> candles = new ArrayList<>();
        LocalDate start = LocalDate.of(2025, 1, 2);
        for (int index = 0; index < 80; index += 1) {
            candles.add(candle(start.plusDays(index), BigDecimal.valueOf(100 + index)));
        }
        for (int index = 0; index < 80; index += 1) {
            candles.add(candle(start.plusDays(80L + index), BigDecimal.valueOf(180 - index)));
        }

        InvestAssistantV3Dto.StrategyBacktestSnapshot snapshot = InvestStrategyBacktestCalculator.calculate(candles);

        assertNotNull(snapshot);
        assertTrue(snapshot.getStrategyMaxDrawdown().compareTo(snapshot.getBenchmarkMaxDrawdown()) > 0);
        assertTrue(snapshot.getNotes().stream().anyMatch(item -> item.contains("과거 일봉")));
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
