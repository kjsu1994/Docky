package community.invest.service;

import community.invest.dto.InvestAssistantV3Dto;
import community.invest.dto.InvestChartDto;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class InvestRiskAdjustedReturnCalculator {

    private static final int TRADING_DAYS_PER_YEAR = 252;
    private static final int SCALE = 4;

    private InvestRiskAdjustedReturnCalculator() {
    }

    static InvestAssistantV3Dto.RiskAdjustedReturnSnapshot calculate(List<InvestChartDto.CandlePoint> rawCandles) {
        List<InvestChartDto.CandlePoint> candles = rawCandles == null
                ? List.of()
                : rawCandles.stream()
                .filter(item -> item != null && StringUtils.hasText(item.getTradingDate()))
                .filter(item -> item.getClose() != null && item.getClose().compareTo(BigDecimal.ZERO) > 0)
                .sorted(Comparator.comparing(InvestChartDto.CandlePoint::getTradingDate))
                .toList();

        if (candles.size() < 30) {
            return null;
        }

        List<BigDecimal> closes = candles.stream()
                .map(InvestChartDto.CandlePoint::getClose)
                .toList();
        List<Double> dailyReturns = buildDailyReturns(closes);
        if (dailyReturns.size() < 2) {
            return null;
        }

        BigDecimal totalReturn = calculateTotalReturn(closes);
        BigDecimal annualizedReturn = calculateAnnualizedReturn(closes, dailyReturns.size());
        BigDecimal annualizedVolatility = toPercent(sampleStandardDeviation(dailyReturns) * Math.sqrt(TRADING_DAYS_PER_YEAR));
        BigDecimal downsideDeviation = toPercent(calculateDownsideDeviation(dailyReturns) * Math.sqrt(TRADING_DAYS_PER_YEAR));
        BigDecimal maxDrawdown = calculateMaxDrawdown(closes);
        BigDecimal sharpeRatio = ratio(annualizedReturn, annualizedVolatility);
        BigDecimal sortinoRatio = ratio(annualizedReturn, downsideDeviation);
        BigDecimal calmarRatio = ratio(annualizedReturn, maxDrawdown.abs());
        BigDecimal positiveDayRatio = BigDecimal.valueOf(dailyReturns.stream().filter(value -> value > 0).count())
                .multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(dailyReturns.size()), SCALE, RoundingMode.HALF_UP);
        int efficiencyScore = resolveEfficiencyScore(sharpeRatio, sortinoRatio, calmarRatio, annualizedReturn, annualizedVolatility);

        return InvestAssistantV3Dto.RiskAdjustedReturnSnapshot.builder()
                .tradingDays(candles.size())
                .totalReturn(totalReturn)
                .annualizedReturn(annualizedReturn)
                .annualizedVolatility(annualizedVolatility)
                .downsideDeviation(downsideDeviation)
                .sharpeRatio(sharpeRatio)
                .sortinoRatio(sortinoRatio)
                .calmarRatio(calmarRatio)
                .positiveDayRatio(positiveDayRatio)
                .efficiencyScore(efficiencyScore)
                .efficiencyLabel(resolveEfficiencyLabel(efficiencyScore))
                .notes(buildNotes(sharpeRatio, sortinoRatio, calmarRatio, annualizedReturn))
                .build();
    }

    private static List<Double> buildDailyReturns(List<BigDecimal> closes) {
        List<Double> returns = new ArrayList<>();
        for (int index = 1; index < closes.size(); index += 1) {
            BigDecimal previous = closes.get(index - 1);
            BigDecimal current = closes.get(index);
            if (previous == null || current == null || previous.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            returns.add(current.divide(previous, 10, RoundingMode.HALF_UP)
                    .subtract(BigDecimal.ONE)
                    .doubleValue());
        }
        return returns;
    }

    private static BigDecimal calculateTotalReturn(List<BigDecimal> closes) {
        BigDecimal first = closes.get(0);
        BigDecimal latest = closes.get(closes.size() - 1);
        return latest.subtract(first)
                .multiply(BigDecimal.valueOf(100))
                .divide(first, SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal calculateAnnualizedReturn(List<BigDecimal> closes, int returnDays) {
        BigDecimal first = closes.get(0);
        BigDecimal latest = closes.get(closes.size() - 1);
        double ratio = latest.divide(first, 10, RoundingMode.HALF_UP).doubleValue();
        double annualized = Math.pow(ratio, TRADING_DAYS_PER_YEAR / (double) Math.max(returnDays, 1)) - 1;
        return toPercent(annualized);
    }

    private static double sampleStandardDeviation(List<Double> values) {
        double average = values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double sumSquares = values.stream()
                .mapToDouble(value -> Math.pow(value - average, 2))
                .sum();
        return Math.sqrt(sumSquares / (values.size() - 1));
    }

    private static double calculateDownsideDeviation(List<Double> values) {
        List<Double> downside = values.stream()
                .filter(value -> value < 0)
                .toList();
        if (downside.isEmpty()) {
            return 0;
        }
        double sumSquares = downside.stream()
                .mapToDouble(value -> value * value)
                .sum();
        return Math.sqrt(sumSquares / downside.size());
    }

    private static BigDecimal calculateMaxDrawdown(List<BigDecimal> closes) {
        BigDecimal peak = closes.get(0);
        BigDecimal worstDrawdown = BigDecimal.ZERO;
        for (BigDecimal close : closes) {
            if (close.compareTo(peak) > 0) {
                peak = close;
            }
            BigDecimal drawdown = close.subtract(peak)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(peak, SCALE, RoundingMode.HALF_UP);
            if (drawdown.compareTo(worstDrawdown) < 0) {
                worstDrawdown = drawdown;
            }
        }
        return worstDrawdown;
    }

    private static BigDecimal ratio(BigDecimal numeratorPercent, BigDecimal denominatorPercent) {
        if (numeratorPercent == null || denominatorPercent == null || denominatorPercent.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        return numeratorPercent.divide(denominatorPercent, SCALE, RoundingMode.HALF_UP);
    }

    private static int resolveEfficiencyScore(
            BigDecimal sharpeRatio,
            BigDecimal sortinoRatio,
            BigDecimal calmarRatio,
            BigDecimal annualizedReturn,
            BigDecimal annualizedVolatility) {
        int score = 50;

        score += scoreRatio(sharpeRatio, 1.0, 0.5, 0.0, 24, 12, -18);
        score += scoreRatio(sortinoRatio, 1.5, 0.8, 0.0, 18, 9, -14);
        score += scoreRatio(calmarRatio, 1.0, 0.5, 0.0, 14, 7, -12);

        if (annualizedReturn.compareTo(BigDecimal.ZERO) < 0) {
            score -= 12;
        } else if (annualizedReturn.compareTo(BigDecimal.valueOf(12)) >= 0) {
            score += 6;
        }

        if (annualizedVolatility.compareTo(BigDecimal.valueOf(45)) >= 0 && score > 55) {
            score -= 8;
        }

        return Math.max(0, Math.min(100, score));
    }

    private static int scoreRatio(
            BigDecimal value,
            double strong,
            double normal,
            double weak,
            int strongPoints,
            int normalPoints,
            int weakPenalty) {
        if (value == null) {
            return 0;
        }
        if (value.compareTo(BigDecimal.valueOf(strong)) >= 0) {
            return strongPoints;
        }
        if (value.compareTo(BigDecimal.valueOf(normal)) >= 0) {
            return normalPoints;
        }
        if (value.compareTo(BigDecimal.valueOf(weak)) < 0) {
            return weakPenalty;
        }
        return 0;
    }

    private static String resolveEfficiencyLabel(Integer score) {
        if (score == null) {
            return "UNAVAILABLE";
        }
        if (score >= 70) {
            return "EFFICIENT";
        }
        if (score >= 50) {
            return "BALANCED";
        }
        return "INEFFICIENT";
    }

    private static List<String> buildNotes(
            BigDecimal sharpeRatio,
            BigDecimal sortinoRatio,
            BigDecimal calmarRatio,
            BigDecimal annualizedReturn) {
        List<String> notes = new ArrayList<>();
        notes.add("Sharpe, Sortino, Calmar는 과거 일봉 기준 위험 대비 수익 효율을 보는 보조 지표입니다.");
        if (sharpeRatio != null && sharpeRatio.compareTo(BigDecimal.ONE) >= 0) {
            notes.add("Sharpe 1 이상은 표본 안에서 변동성 대비 수익 효율이 양호했다는 뜻입니다.");
        }
        if (sortinoRatio != null && sortinoRatio.compareTo(BigDecimal.ZERO) < 0) {
            notes.add("Sortino가 음수이면 하락 변동을 감수한 보상이 충분하지 않았던 구간입니다.");
        }
        if (calmarRatio != null && calmarRatio.compareTo(BigDecimal.valueOf(0.5)) < 0) {
            notes.add("Calmar가 낮으면 최대 낙폭 대비 회복/수익 효율이 약합니다.");
        }
        if (annualizedReturn != null && annualizedReturn.compareTo(BigDecimal.ZERO) < 0) {
            notes.add("연환산 수익률이 음수라면 신규 매수 전 진입 근거를 더 엄격하게 확인해야 합니다.");
        }
        return notes;
    }

    private static BigDecimal toPercent(double ratio) {
        return BigDecimal.valueOf(ratio * 100).setScale(SCALE, RoundingMode.HALF_UP);
    }
}
