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

class InvestScenarioStressCalculatorTest {

    @Test
    void calculatesWorstRollingLossCasesFromDailyCandles() {
        List<InvestChartDto.CandlePoint> candles = new ArrayList<>();
        LocalDate start = LocalDate.of(2025, 1, 2);
        for (int index = 0; index < 80; index += 1) {
            candles.add(candle(start.plusDays(index), BigDecimal.valueOf(100 + index)));
        }

        InvestAssistantV3Dto.ScenarioStressSnapshot snapshot = InvestScenarioStressCalculator.calculate(candles);

        assertNotNull(snapshot);
        assertEquals(80, snapshot.getTradingDays());
        assertEquals("LOW", snapshot.getRiskLabel());
        assertEquals(3, snapshot.getCases().size());
        assertTrue(snapshot.getCases().stream().anyMatch(item -> item.getHorizonTradingDays() == 20));
    }

    @Test
    void marksLargeHistoricalLossPathAsHighStress() {
        List<BigDecimal> closes = List.of(
                BigDecimal.valueOf(100),
                BigDecimal.valueOf(104),
                BigDecimal.valueOf(108),
                BigDecimal.valueOf(75),
                BigDecimal.valueOf(72),
                BigDecimal.valueOf(70),
                BigDecimal.valueOf(69),
                BigDecimal.valueOf(68),
                BigDecimal.valueOf(67),
                BigDecimal.valueOf(66),
                BigDecimal.valueOf(65),
                BigDecimal.valueOf(64),
                BigDecimal.valueOf(63),
                BigDecimal.valueOf(62),
                BigDecimal.valueOf(61),
                BigDecimal.valueOf(60),
                BigDecimal.valueOf(59),
                BigDecimal.valueOf(58),
                BigDecimal.valueOf(57),
                BigDecimal.valueOf(56),
                BigDecimal.valueOf(55),
                BigDecimal.valueOf(54));
        LocalDate start = LocalDate.of(2025, 1, 2);
        List<InvestChartDto.CandlePoint> candles = new ArrayList<>();
        for (int index = 0; index < closes.size(); index += 1) {
            candles.add(candle(start.plusDays(index), closes.get(index)));
        }

        InvestAssistantV3Dto.ScenarioStressSnapshot snapshot = InvestScenarioStressCalculator.calculate(candles);

        assertNotNull(snapshot);
        assertEquals("HIGH", snapshot.getRiskLabel());
        assertTrue(snapshot.getCases().stream()
                .filter(item -> item.getHorizonTradingDays() == 20)
                .findFirst()
                .orElseThrow()
                .getWorstReturn()
                .compareTo(BigDecimal.valueOf(-40)) <= 0);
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
