package community.invest.service;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class UsTechnicalIndicatorCalculatorTest {

    @Test
    void calculatesIndicatorsWhenEnoughDailyClosesExist() {
        List<BigDecimal> closes = new ArrayList<>();
        for (int i = 0; i < 250; i++) {
            closes.add(BigDecimal.valueOf(300 - i));
        }

        UsTechnicalIndicatorCalculator.Indicators indicators = UsTechnicalIndicatorCalculator.calculate(closes);

        assertNotNull(indicators.getSma20());
        assertNotNull(indicators.getSma50());
        assertNotNull(indicators.getSma200());
        assertNotNull(indicators.getRsi14());
        assertNotNull(indicators.getMacd());
        assertNotNull(indicators.getMacdSignal());
        assertNotNull(indicators.getMacdHistogram());
    }

    @Test
    void returnsEmptyIndicatorFieldsWhenHistoryIsTooShort() {
        List<BigDecimal> closes = List.of(BigDecimal.valueOf(100), BigDecimal.valueOf(99), BigDecimal.valueOf(98));

        UsTechnicalIndicatorCalculator.Indicators indicators = UsTechnicalIndicatorCalculator.calculate(closes);

        assertNull(indicators.getSma20());
        assertNull(indicators.getRsi14());
        assertNull(indicators.getMacd());
    }
}
