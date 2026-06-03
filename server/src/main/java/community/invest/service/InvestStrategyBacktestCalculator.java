package community.invest.service;

import community.invest.dto.InvestAssistantV3Dto;
import community.invest.dto.InvestChartDto;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class InvestStrategyBacktestCalculator {

    private static final int FAST_SMA_PERIOD = 20;
    private static final int SLOW_SMA_PERIOD = 60;
    private static final int MIN_BACKTEST_DAYS = 90;
    private static final int SCALE = 4;

    private InvestStrategyBacktestCalculator() {
    }

    static InvestAssistantV3Dto.StrategyBacktestSnapshot calculate(List<InvestChartDto.CandlePoint> rawCandles) {
        List<InvestChartDto.CandlePoint> candles = rawCandles == null
                ? List.of()
                : rawCandles.stream()
                .filter(item -> item != null && StringUtils.hasText(item.getTradingDate()))
                .filter(item -> item.getClose() != null && item.getClose().compareTo(BigDecimal.ZERO) > 0)
                .sorted(Comparator.comparing(InvestChartDto.CandlePoint::getTradingDate))
                .toList();

        if (candles.size() < MIN_BACKTEST_DAYS) {
            return null;
        }

        List<BigDecimal> closes = candles.stream()
                .map(InvestChartDto.CandlePoint::getClose)
                .toList();

        double benchmarkEquity = 1.0;
        double strategyEquity = 1.0;
        double benchmarkPeak = 1.0;
        double strategyPeak = 1.0;
        double benchmarkMaxDrawdown = 0.0;
        double strategyMaxDrawdown = 0.0;
        int investedDays = 0;
        int signalDays = 0;
        int tradeCount = 0;
        int winningInvestedDays = 0;
        boolean previousInvested = false;

        for (int index = 1; index < closes.size(); index += 1) {
            BigDecimal previousClose = closes.get(index - 1);
            BigDecimal currentClose = closes.get(index);
            if (previousClose.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            double dailyReturn = currentClose.divide(previousClose, 10, RoundingMode.HALF_UP)
                    .subtract(BigDecimal.ONE)
                    .doubleValue();
            boolean invested = isTrendOn(closes, index - 1);

            benchmarkEquity *= 1.0 + dailyReturn;
            if (invested) {
                strategyEquity *= 1.0 + dailyReturn;
                investedDays += 1;
                if (dailyReturn > 0) {
                    winningInvestedDays += 1;
                }
            }
            if (index - 1 >= SLOW_SMA_PERIOD - 1) {
                signalDays += 1;
            }

            if (invested && !previousInvested) {
                tradeCount += 1;
            }
            previousInvested = invested;

            benchmarkPeak = Math.max(benchmarkPeak, benchmarkEquity);
            strategyPeak = Math.max(strategyPeak, strategyEquity);
            benchmarkMaxDrawdown = Math.min(benchmarkMaxDrawdown, (benchmarkEquity / benchmarkPeak) - 1.0);
            strategyMaxDrawdown = Math.min(strategyMaxDrawdown, (strategyEquity / strategyPeak) - 1.0);
        }

        BigDecimal benchmarkReturn = toPercent(benchmarkEquity - 1.0);
        BigDecimal strategyReturn = toPercent(strategyEquity - 1.0);
        BigDecimal benchmarkDrawdown = toPercent(benchmarkMaxDrawdown);
        BigDecimal strategyDrawdown = toPercent(strategyMaxDrawdown);
        BigDecimal exposurePercent = signalDays == 0
                ? BigDecimal.ZERO
                : BigDecimal.valueOf(investedDays * 100.0 / signalDays).setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal winRate = investedDays == 0
                ? null
                : BigDecimal.valueOf(winningInvestedDays * 100.0 / investedDays).setScale(SCALE, RoundingMode.HALF_UP);
        String signal = resolveSignal(benchmarkReturn, strategyReturn, benchmarkDrawdown, strategyDrawdown);

        return InvestAssistantV3Dto.StrategyBacktestSnapshot.builder()
                .strategyName("SMA20/SMA60 추세 필터")
                .tradingDays(candles.size())
                .benchmarkReturn(benchmarkReturn)
                .strategyReturn(strategyReturn)
                .benchmarkMaxDrawdown(benchmarkDrawdown)
                .strategyMaxDrawdown(strategyDrawdown)
                .exposurePercent(exposurePercent)
                .tradeCount(tradeCount)
                .winRate(winRate)
                .signal(signal)
                .summary(buildSummary(signal, benchmarkReturn, strategyReturn, benchmarkDrawdown, strategyDrawdown))
                .notes(buildNotes(signal, exposurePercent, tradeCount))
                .build();
    }

    private static boolean isTrendOn(List<BigDecimal> closes, int signalIndex) {
        if (signalIndex < SLOW_SMA_PERIOD - 1) {
            return false;
        }
        BigDecimal close = closes.get(signalIndex);
        BigDecimal fastSma = simpleMovingAverage(closes, signalIndex, FAST_SMA_PERIOD);
        BigDecimal slowSma = simpleMovingAverage(closes, signalIndex, SLOW_SMA_PERIOD);
        return fastSma != null
                && slowSma != null
                && close.compareTo(slowSma) >= 0
                && fastSma.compareTo(slowSma) >= 0;
    }

    private static BigDecimal simpleMovingAverage(List<BigDecimal> closes, int endIndex, int period) {
        if (endIndex < period - 1) {
            return null;
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (int index = endIndex - period + 1; index <= endIndex; index += 1) {
            sum = sum.add(closes.get(index));
        }
        return sum.divide(BigDecimal.valueOf(period), SCALE, RoundingMode.HALF_UP);
    }

    private static String resolveSignal(
            BigDecimal benchmarkReturn,
            BigDecimal strategyReturn,
            BigDecimal benchmarkMaxDrawdown,
            BigDecimal strategyMaxDrawdown) {
        BigDecimal returnGap = strategyReturn.subtract(benchmarkReturn);
        BigDecimal drawdownImprovement = strategyMaxDrawdown.subtract(benchmarkMaxDrawdown);
        if (returnGap.compareTo(BigDecimal.valueOf(5)) >= 0
                || (returnGap.compareTo(BigDecimal.ZERO) >= 0 && drawdownImprovement.compareTo(BigDecimal.valueOf(5)) >= 0)) {
            return "OUTPERFORMED";
        }
        if (returnGap.compareTo(BigDecimal.valueOf(-8)) <= 0
                && drawdownImprovement.compareTo(BigDecimal.valueOf(3)) < 0) {
            return "UNDERPERFORMED";
        }
        return "MIXED";
    }

    private static String buildSummary(
            String signal,
            BigDecimal benchmarkReturn,
            BigDecimal strategyReturn,
            BigDecimal benchmarkMaxDrawdown,
            BigDecimal strategyMaxDrawdown) {
        if ("OUTPERFORMED".equals(signal)) {
            return "최근 일봉 구간에서 추세 필터가 단순 보유 대비 성과 또는 낙폭 관리에 유리했습니다.";
        }
        if ("UNDERPERFORMED".equals(signal)) {
            return "최근 일봉 구간에서 추세 필터가 단순 보유보다 불리했습니다. 잦은 신호 전환 구간일 수 있습니다.";
        }
        return "최근 일봉 구간에서 추세 필터와 단순 보유 결과가 엇갈렸습니다. 수익률 "
                + strategyReturn.stripTrailingZeros().toPlainString()
                + "%, 단순 보유 "
                + benchmarkReturn.stripTrailingZeros().toPlainString()
                + "%, 전략 최대낙폭 "
                + strategyMaxDrawdown.stripTrailingZeros().toPlainString()
                + "%, 단순 보유 최대낙폭 "
                + benchmarkMaxDrawdown.stripTrailingZeros().toPlainString()
                + "%입니다.";
    }

    private static List<String> buildNotes(String signal, BigDecimal exposurePercent, int tradeCount) {
        List<String> notes = new ArrayList<>();
        notes.add("이 결과는 과거 일봉으로 계산한 보조 검증이며 미래 수익을 보장하지 않습니다.");
        notes.add("신호는 전일 종가 기준 SMA20/SMA60 추세 조건으로 다음 거래일 보유 여부를 판단합니다.");
        notes.add("전략 노출 비중은 " + exposurePercent.stripTrailingZeros().toPlainString()
                + "%이고 진입 횟수는 " + tradeCount + "회입니다.");
        if ("UNDERPERFORMED".equals(signal)) {
            notes.add("횡보장에서는 이동평균 전략이 단순 보유보다 잦은 손실을 만들 수 있습니다.");
        }
        return notes;
    }

    private static BigDecimal toPercent(double ratio) {
        return BigDecimal.valueOf(ratio * 100).setScale(SCALE, RoundingMode.HALF_UP);
    }
}
