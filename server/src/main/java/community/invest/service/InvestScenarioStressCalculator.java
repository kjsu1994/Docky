package community.invest.service;

import community.invest.dto.InvestAssistantV3Dto;
import community.invest.dto.InvestChartDto;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class InvestScenarioStressCalculator {

    private static final int SCALE = 4;

    private InvestScenarioStressCalculator() {
    }

    static InvestAssistantV3Dto.ScenarioStressSnapshot calculate(List<InvestChartDto.CandlePoint> rawCandles) {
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

        List<InvestAssistantV3Dto.ScenarioStressCase> cases = new ArrayList<>();
        addCase(cases, calculateWorstCase(candles, 1, "1거래일"));
        addCase(cases, calculateWorstCase(candles, 5, "5거래일"));
        addCase(cases, calculateWorstCase(candles, 20, "20거래일"));

        if (cases.isEmpty()) {
            return null;
        }

        String riskLabel = resolveRiskLabel(cases);
        return InvestAssistantV3Dto.ScenarioStressSnapshot.builder()
                .tradingDays(candles.size())
                .cases(cases)
                .riskLabel(riskLabel)
                .summary(buildSummary(cases))
                .notes(buildNotes(riskLabel))
                .build();
    }

    private static void addCase(
            List<InvestAssistantV3Dto.ScenarioStressCase> cases,
            InvestAssistantV3Dto.ScenarioStressCase item) {
        if (item != null) {
            cases.add(item);
        }
    }

    private static InvestAssistantV3Dto.ScenarioStressCase calculateWorstCase(
            List<InvestChartDto.CandlePoint> candles,
            int horizonTradingDays,
            String horizon) {
        if (candles.size() <= horizonTradingDays) {
            return null;
        }

        BigDecimal worstReturn = null;
        int worstStartIndex = 0;
        int worstEndIndex = horizonTradingDays;

        for (int endIndex = horizonTradingDays; endIndex < candles.size(); endIndex += 1) {
            int startIndex = endIndex - horizonTradingDays;
            BigDecimal startClose = candles.get(startIndex).getClose();
            BigDecimal endClose = candles.get(endIndex).getClose();
            if (startClose == null || endClose == null || startClose.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            BigDecimal rollingReturn = endClose.subtract(startClose)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(startClose, SCALE, RoundingMode.HALF_UP);
            if (worstReturn == null || rollingReturn.compareTo(worstReturn) < 0) {
                worstReturn = rollingReturn;
                worstStartIndex = startIndex;
                worstEndIndex = endIndex;
            }
        }

        if (worstReturn == null) {
            return null;
        }

        return InvestAssistantV3Dto.ScenarioStressCase.builder()
                .horizon(horizon)
                .horizonTradingDays(horizonTradingDays)
                .worstReturn(worstReturn)
                .startDate(candles.get(worstStartIndex).getTradingDate())
                .endDate(candles.get(worstEndIndex).getTradingDate())
                .build();
    }

    private static String resolveRiskLabel(List<InvestAssistantV3Dto.ScenarioStressCase> cases) {
        BigDecimal oneDay = findWorstReturn(cases, 1);
        BigDecimal fiveDay = findWorstReturn(cases, 5);
        BigDecimal twentyDay = findWorstReturn(cases, 20);

        if (atOrBelow(oneDay, -7) || atOrBelow(fiveDay, -12) || atOrBelow(twentyDay, -30)) {
            return "HIGH";
        }
        if (atOrBelow(oneDay, -4) || atOrBelow(fiveDay, -7) || atOrBelow(twentyDay, -15)) {
            return "MEDIUM";
        }
        return "LOW";
    }

    private static BigDecimal findWorstReturn(List<InvestAssistantV3Dto.ScenarioStressCase> cases, int horizonTradingDays) {
        return cases.stream()
                .filter(item -> item.getHorizonTradingDays() != null && item.getHorizonTradingDays() == horizonTradingDays)
                .map(InvestAssistantV3Dto.ScenarioStressCase::getWorstReturn)
                .findFirst()
                .orElse(null);
    }

    private static boolean atOrBelow(BigDecimal value, int threshold) {
        return value != null && value.compareTo(BigDecimal.valueOf(threshold)) <= 0;
    }

    private static String buildSummary(List<InvestAssistantV3Dto.ScenarioStressCase> cases) {
        InvestAssistantV3Dto.ScenarioStressCase target = cases.stream()
                .filter(item -> item.getHorizonTradingDays() != null && item.getHorizonTradingDays() == 20)
                .findFirst()
                .orElse(cases.get(cases.size() - 1));
        return "과거 일봉 기준 " + target.getHorizon() + " 최악 구간 수익률은 "
                + target.getWorstReturn().stripTrailingZeros().toPlainString()
                + "%입니다.";
    }

    private static List<String> buildNotes(String riskLabel) {
        List<String> notes = new ArrayList<>();
        notes.add("과거 최악 구간은 미래 손실을 보장하거나 제한하지 않지만, 매수 전 감당 가능한 손실 규모를 확인하는 기준입니다.");
        if ("HIGH".equals(riskLabel)) {
            notes.add("최악 구간 손실이 커서 일괄 매수보다 비중 축소, 분할 매수, 손절 기준 사전 설정이 필요합니다.");
        } else if ("MEDIUM".equals(riskLabel)) {
            notes.add("중간 수준의 급락 구간이 확인되어 손실 예산과 알림가를 함께 설정하는 편이 좋습니다.");
        } else {
            notes.add("표본 내 최악 손실은 상대적으로 제한적이지만 단일 종목 집중 투자 위험은 별도로 관리해야 합니다.");
        }
        return notes;
    }
}
