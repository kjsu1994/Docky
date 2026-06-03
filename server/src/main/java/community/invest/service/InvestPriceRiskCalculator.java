package community.invest.service;

import community.invest.dto.InvestAssistantV3Dto;
import community.invest.dto.InvestChartDto;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class InvestPriceRiskCalculator {

    private static final int TRADING_DAYS_PER_YEAR = 252;
    private static final int THREE_MONTH_TRADING_DAYS = 63;
    private static final int SCALE = 4;

    private InvestPriceRiskCalculator() {
    }

    static InvestAssistantV3Dto.PriceRiskSnapshot calculate(List<InvestChartDto.CandlePoint> rawCandles) {
        List<InvestChartDto.CandlePoint> candles = rawCandles == null
                ? List.of()
                : rawCandles.stream()
                .filter(item -> item != null && StringUtils.hasText(item.getTradingDate()))
                .filter(item -> item.getClose() != null && item.getClose().compareTo(BigDecimal.ZERO) > 0)
                .sorted(Comparator.comparing(InvestChartDto.CandlePoint::getTradingDate))
                .toList();

        if (candles.size() < 2) {
            return null;
        }

        List<BigDecimal> closes = candles.stream()
                .map(InvestChartDto.CandlePoint::getClose)
                .toList();
        List<Double> dailyReturns = buildDailyReturns(closes);
        if (dailyReturns.isEmpty()) {
            return null;
        }

        BigDecimal annualizedVolatility = toPercent(sampleStandardDeviation(dailyReturns) * Math.sqrt(TRADING_DAYS_PER_YEAR));
        BigDecimal averageDailyMove = toPercent(dailyReturns.stream().mapToDouble(Math::abs).average().orElse(0));
        BigDecimal maxDrawdown = calculateMaxDrawdown(closes);
        BigDecimal dailyValueAtRisk95 = calculateHistoricalValueAtRisk95(dailyReturns);
        Integer riskScore = resolveRiskScore(annualizedVolatility, maxDrawdown, dailyValueAtRisk95);

        return InvestAssistantV3Dto.PriceRiskSnapshot.builder()
                .tradingDays(candles.size())
                .trailingReturn3m(calculateTrailingReturn(closes, THREE_MONTH_TRADING_DAYS))
                .trailingReturn1y(calculateTrailingReturn(closes, TRADING_DAYS_PER_YEAR))
                .annualizedVolatility(annualizedVolatility)
                .averageDailyMove(averageDailyMove)
                .maxDrawdown(maxDrawdown)
                .dailyValueAtRisk95(dailyValueAtRisk95)
                .riskScore(riskScore)
                .riskLabel(resolveRiskLabel(riskScore))
                .notes(buildNotes(annualizedVolatility, maxDrawdown, dailyValueAtRisk95))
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

    private static double sampleStandardDeviation(List<Double> values) {
        if (values.size() < 2) {
            return 0;
        }
        double average = values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double sumSquares = values.stream()
                .mapToDouble(value -> Math.pow(value - average, 2))
                .sum();
        return Math.sqrt(sumSquares / (values.size() - 1));
    }

    private static BigDecimal calculateTrailingReturn(List<BigDecimal> closes, int lookbackDays) {
        if (closes.size() < 2) {
            return null;
        }
        int latestIndex = closes.size() - 1;
        int startIndex = Math.max(0, latestIndex - lookbackDays);
        BigDecimal start = closes.get(startIndex);
        BigDecimal latest = closes.get(latestIndex);
        if (start == null || latest == null || start.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        return latest.subtract(start)
                .multiply(BigDecimal.valueOf(100))
                .divide(start, SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal calculateMaxDrawdown(List<BigDecimal> closes) {
        BigDecimal peak = closes.get(0);
        BigDecimal worstDrawdown = BigDecimal.ZERO;
        for (BigDecimal close : closes) {
            if (close.compareTo(peak) > 0) {
                peak = close;
            }
            if (peak.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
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

    private static BigDecimal calculateHistoricalValueAtRisk95(List<Double> dailyReturns) {
        List<Double> sorted = dailyReturns.stream().sorted().toList();
        int percentileIndex = Math.max(0, (int) Math.floor((sorted.size() - 1) * 0.05));
        double percentile = sorted.get(percentileIndex);
        return toPercent(Math.max(0, -percentile));
    }

    private static Integer resolveRiskScore(
            BigDecimal annualizedVolatility,
            BigDecimal maxDrawdown,
            BigDecimal dailyValueAtRisk95) {
        int score = 72;

        if (annualizedVolatility.compareTo(BigDecimal.valueOf(55)) >= 0) {
            score -= 24;
        } else if (annualizedVolatility.compareTo(BigDecimal.valueOf(35)) >= 0) {
            score -= 14;
        } else if (annualizedVolatility.compareTo(BigDecimal.valueOf(20)) <= 0) {
            score += 8;
        }

        if (maxDrawdown.compareTo(BigDecimal.valueOf(-50)) <= 0) {
            score -= 26;
        } else if (maxDrawdown.compareTo(BigDecimal.valueOf(-30)) <= 0) {
            score -= 16;
        } else if (maxDrawdown.compareTo(BigDecimal.valueOf(-15)) <= 0) {
            score -= 6;
        } else {
            score += 5;
        }

        if (dailyValueAtRisk95.compareTo(BigDecimal.valueOf(5)) >= 0) {
            score -= 14;
        } else if (dailyValueAtRisk95.compareTo(BigDecimal.valueOf(3)) >= 0) {
            score -= 8;
        } else if (dailyValueAtRisk95.compareTo(BigDecimal.valueOf(1.5)) <= 0) {
            score += 5;
        }

        return Math.max(0, Math.min(100, score));
    }

    private static String resolveRiskLabel(Integer riskScore) {
        if (riskScore == null) {
            return "UNAVAILABLE";
        }
        if (riskScore >= 70) {
            return "LOW";
        }
        if (riskScore >= 50) {
            return "MEDIUM";
        }
        return "HIGH";
    }

    private static List<String> buildNotes(
            BigDecimal annualizedVolatility,
            BigDecimal maxDrawdown,
            BigDecimal dailyValueAtRisk95) {
        List<String> notes = new ArrayList<>();
        if (annualizedVolatility.compareTo(BigDecimal.valueOf(35)) >= 0) {
            notes.add("연환산 변동성이 높아 분할 매수와 손실 기준을 보수적으로 잡아야 합니다.");
        } else {
            notes.add("최근 가격 변동성은 계산 기준상 관리 가능한 범위입니다.");
        }
        if (maxDrawdown.compareTo(BigDecimal.valueOf(-30)) <= 0) {
            notes.add("최근 구간 최대 낙폭이 커서 고점 매수 리스크를 반드시 확인해야 합니다.");
        }
        if (dailyValueAtRisk95.compareTo(BigDecimal.valueOf(3)) >= 0) {
            notes.add("과거 일간 손실 분포상 하루 손실 폭이 커질 수 있습니다.");
        }
        return notes;
    }

    private static BigDecimal toPercent(double ratio) {
        return BigDecimal.valueOf(ratio * 100).setScale(SCALE, RoundingMode.HALF_UP);
    }
}
