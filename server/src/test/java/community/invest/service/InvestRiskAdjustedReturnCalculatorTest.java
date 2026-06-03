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

class InvestRiskAdjustedReturnCalculatorTest {

    @Test
    void calculatesRiskAdjustedReturnMetricsForRisingPath() {
        List<InvestChartDto.CandlePoint> candles = new ArrayList<>();
        LocalDate start = LocalDate.of(2025, 1, 2);
        for (int index = 0; index < 180; index += 1) {
            BigDecimal close = BigDecimal.valueOf(100 + index)
                    .add(BigDecimal.valueOf(index % 6 == 0 ? -1 : 1));
            candles.add(candle(start.plusDays(index), close));
        }

        InvestAssistantV3Dto.RiskAdjustedReturnSnapshot snapshot = InvestRiskAdjustedReturnCalculator.calculate(candles);

        assertNotNull(snapshot);
        assertEquals(180, snapshot.getTradingDays());
        assertTrue(snapshot.getAnnualizedReturn().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(snapshot.getSharpeRatio().compareTo(BigDecimal.ZERO) > 0);
        assertTrue(snapshot.getEfficiencyScore() >= 60);
        assertTrue(List.of("EFFICIENT", "BALANCED").contains(snapshot.getEfficiencyLabel()));
    }

    @Test
    void marksNegativePathAsInefficient() {
        List<InvestChartDto.CandlePoint> candles = new ArrayList<>();
        LocalDate start = LocalDate.of(2025, 1, 2);
        for (int index = 0; index < 120; index += 1) {
            BigDecimal close = BigDecimal.valueOf(160 - index);
            candles.add(candle(start.plusDays(index), close));
        }

        InvestAssistantV3Dto.RiskAdjustedReturnSnapshot snapshot = InvestRiskAdjustedReturnCalculator.calculate(candles);

        assertNotNull(snapshot);
        assertTrue(snapshot.getAnnualizedReturn().compareTo(BigDecimal.ZERO) < 0);
        assertTrue(snapshot.getSharpeRatio().compareTo(BigDecimal.ZERO) < 0);
        assertEquals("INEFFICIENT", snapshot.getEfficiencyLabel());
        assertTrue(snapshot.getNotes().stream().anyMatch(item -> item.contains("연환산 수익률")));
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
