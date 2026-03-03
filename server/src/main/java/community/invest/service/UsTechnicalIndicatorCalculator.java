package community.invest.service;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class UsTechnicalIndicatorCalculator {

    private UsTechnicalIndicatorCalculator() {
    }

    public static Indicators calculate(List<BigDecimal> closes) {
        if (closes == null || closes.isEmpty()) {
            return Indicators.empty();
        }

        BigDecimal sma20 = calculateSma(closes, 20);
        BigDecimal sma50 = calculateSma(closes, 50);
        BigDecimal sma200 = calculateSma(closes, 200);
        BigDecimal rsi14 = calculateRsi(closes, 14);
        Macd macd = calculateMacd(closes);

        return Indicators.builder()
                .sma20(sma20)
                .sma50(sma50)
                .sma200(sma200)
                .rsi14(rsi14)
                .macd(macd.getMacd())
                .macdSignal(macd.getSignal())
                .macdHistogram(macd.getHistogram())
                .build();
    }

    private static BigDecimal calculateSma(List<BigDecimal> closes, int period) {
        if (closes.size() < period) {
            return null;
        }

        BigDecimal sum = BigDecimal.ZERO;
        for (int i = 0; i < period; i++) {
            sum = sum.add(closes.get(i));
        }
        return sum.divide(BigDecimal.valueOf(period), 4, RoundingMode.HALF_UP);
    }

    private static BigDecimal calculateRsi(List<BigDecimal> closes, int period) {
        if (closes.size() <= period) {
            return null;
        }

        BigDecimal gains = BigDecimal.ZERO;
        BigDecimal losses = BigDecimal.ZERO;
        for (int i = 0; i < period; i++) {
            BigDecimal diff = closes.get(i).subtract(closes.get(i + 1));
            if (diff.compareTo(BigDecimal.ZERO) > 0) {
                gains = gains.add(diff);
            } else {
                losses = losses.add(diff.abs());
            }
        }

        if (losses.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.valueOf(100);
        }

        BigDecimal averageGain = gains.divide(BigDecimal.valueOf(period), 6, RoundingMode.HALF_UP);
        BigDecimal averageLoss = losses.divide(BigDecimal.valueOf(period), 6, RoundingMode.HALF_UP);
        BigDecimal rs = averageGain.divide(averageLoss, 6, RoundingMode.HALF_UP);
        return BigDecimal.valueOf(100)
                .subtract(BigDecimal.valueOf(100)
                        .divide(BigDecimal.ONE.add(rs), 4, RoundingMode.HALF_UP));
    }

    private static Macd calculateMacd(List<BigDecimal> closes) {
        if (closes.size() < 35) {
            return Macd.empty();
        }

        List<BigDecimal> chronological = new ArrayList<>(closes);
        Collections.reverse(chronological);

        List<BigDecimal> ema12Series = calculateEmaSeries(chronological, 12);
        List<BigDecimal> ema26Series = calculateEmaSeries(chronological, 26);
        int size = Math.min(ema12Series.size(), ema26Series.size());
        if (size == 0) {
            return Macd.empty();
        }

        List<BigDecimal> macdSeries = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            macdSeries.add(ema12Series.get(i).subtract(ema26Series.get(i)));
        }

        List<BigDecimal> signalSeries = calculateEmaSeries(macdSeries, 9);
        if (signalSeries.isEmpty()) {
            return Macd.empty();
        }

        BigDecimal macd = scale(macdSeries.get(macdSeries.size() - 1));
        BigDecimal signal = scale(signalSeries.get(signalSeries.size() - 1));
        return Macd.builder()
                .macd(macd)
                .signal(signal)
                .histogram(scale(macd.subtract(signal)))
                .build();
    }

    private static List<BigDecimal> calculateEmaSeries(List<BigDecimal> values, int period) {
        if (values.size() < period) {
            return List.of();
        }

        List<BigDecimal> series = new ArrayList<>();
        BigDecimal multiplier = BigDecimal.valueOf(2)
                .divide(BigDecimal.valueOf(period + 1L), 8, RoundingMode.HALF_UP);

        BigDecimal seed = BigDecimal.ZERO;
        for (int i = 0; i < period; i++) {
            seed = seed.add(values.get(i));
        }
        BigDecimal ema = seed.divide(BigDecimal.valueOf(period), 8, RoundingMode.HALF_UP);
        series.add(ema);

        for (int i = period; i < values.size(); i++) {
            ema = values.get(i).subtract(ema)
                    .multiply(multiplier)
                    .add(ema);
            series.add(ema);
        }
        return series;
    }

    private static BigDecimal scale(BigDecimal value) {
        return value == null ? null : value.setScale(4, RoundingMode.HALF_UP);
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class Indicators {
        private BigDecimal sma20;
        private BigDecimal sma50;
        private BigDecimal sma200;
        private BigDecimal rsi14;
        private BigDecimal macd;
        private BigDecimal macdSignal;
        private BigDecimal macdHistogram;

        public static Indicators empty() {
            return Indicators.builder().build();
        }
    }

    @Getter
    @Builder
    @AllArgsConstructor
    private static class Macd {
        private BigDecimal macd;
        private BigDecimal signal;
        private BigDecimal histogram;

        private static Macd empty() {
            return Macd.builder().build();
        }
    }
}
