package community.invest.service;

import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import community.invest.dto.InvestAssistantV3Dto;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
public class InvestOpinionEngine {

    public InvestAssistantDto.Opinion buildOpinion(InvestMarket market, InvestAssistantDto.FinancialSummary financialSummary) {
        if (market == InvestMarket.US) {
            return buildUsOpinion(financialSummary);
        }

        if (financialSummary == null) {
            return InvestAssistantDto.Opinion.builder()
                    .signal("INSUFFICIENT_DATA")
                    .score(0)
                    .summary("DART 재무 데이터가 없어 국내 종목 의견을 계산할 수 없습니다.")
                    .positives(List.of())
                    .risks(List.of("이 종목 코드에 대한 연간 DART 재무제표를 찾지 못했습니다."))
                    .build();
        }

        int score = 50;
        List<String> positives = new ArrayList<>();
        List<String> risks = new ArrayList<>();

        // 재무 건전성/수익성 룰은 deterministic engine으로 고정하고, 설명만 확장 가능하게 유지한다.
        if (isPositive(financialSummary.getOperatingIncome())) {
            score += 15;
            positives.add("영업이익이 흑자입니다.");
        } else {
            score -= 20;
            risks.add("영업이익이 적자입니다.");
        }

        if (isPositive(financialSummary.getNetIncome())) {
            score += 10;
            positives.add("당기순이익이 흑자입니다.");
        } else {
            score -= 15;
            risks.add("당기순이익이 적자입니다.");
        }

        BigDecimal revenueGrowthRate = financialSummary.getRevenueGrowthRate();
        if (revenueGrowthRate != null) {
            if (revenueGrowthRate.compareTo(BigDecimal.TEN) >= 0) {
                score += 10;
                positives.add("매출 성장률이 전년 대비 10% 이상입니다.");
            } else if (revenueGrowthRate.compareTo(BigDecimal.ZERO) >= 0) {
                score += 5;
                positives.add("매출이 전년 대비 성장했습니다.");
            } else {
                score -= 10;
                risks.add("매출이 전년 대비 감소했습니다.");
            }
        } else {
            risks.add("연간 DART 데이터만으로는 매출 성장률을 계산할 수 없습니다.");
        }

        BigDecimal debtRatio = financialSummary.getDebtRatio();
        if (debtRatio != null) {
            if (debtRatio.compareTo(BigDecimal.valueOf(100)) <= 0) {
                score += 10;
                positives.add("부채비율이 100% 이하입니다.");
            } else if (debtRatio.compareTo(BigDecimal.valueOf(200)) <= 0) {
                score += 5;
                positives.add("부채비율이 관리 가능한 범위입니다.");
            } else if (debtRatio.compareTo(BigDecimal.valueOf(250)) > 0) {
                score -= 10;
                risks.add("부채비율이 250%를 초과합니다.");
            }
        }

        BigDecimal currentRatio = financialSummary.getCurrentRatio();
        if (currentRatio != null) {
            if (currentRatio.compareTo(BigDecimal.valueOf(150)) >= 0) {
                score += 10;
                positives.add("유동비율이 높아 단기 유동성이 안정적입니다.");
            } else if (currentRatio.compareTo(BigDecimal.valueOf(100)) >= 0) {
                score += 5;
                positives.add("유동비율이 100% 이상입니다.");
            } else if (currentRatio.compareTo(BigDecimal.valueOf(70)) < 0) {
                score -= 10;
                risks.add("유동비율이 70% 미만이라 단기 유동성 부담 신호일 수 있습니다.");
            }
        }

        if (!isPositive(financialSummary.getTotalEquity())) {
            score -= 20;
            risks.add("자본총계가 양수가 아닙니다.");
        }

        score = Math.max(0, Math.min(100, score));
        String signal = score >= 70 ? "POSITIVE" : (score >= 45 ? "NEUTRAL" : "CAUTION");
        String summary = buildSummary(signal, financialSummary);

        return InvestAssistantDto.Opinion.builder()
                .signal(signal)
                .score(score)
                .summary(summary)
                .positives(positives)
                .risks(risks)
                .build();
    }

    private String buildSummary(String signal, InvestAssistantDto.FinancialSummary financialSummary) {
        if ("POSITIVE".equals(signal)) {
            return "연간 DART 기준으로 수익성과 재무 안정성이 비교적 양호한 편입니다.";
        }
        if ("NEUTRAL".equals(signal)) {
            return "연간 DART 지표가 혼재되어 있어 차트, 밸류에이션, 최근 이슈를 함께 봐야 합니다.";
        }
        return "연간 DART 지표에서 재무 주의 신호가 보여 부채, 수익성, 최근 이슈를 먼저 점검하는 편이 좋습니다.";
    }

    private boolean isPositive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    private InvestAssistantDto.Opinion buildUsOpinion(InvestAssistantDto.FinancialSummary financialSummary) {
        if (financialSummary == null) {
            return InvestAssistantDto.Opinion.builder()
                    .signal("INSUFFICIENT_DATA")
                    .score(0)
                    .summary("미국 종목 공급자 데이터가 없어 의견을 계산할 수 없습니다.")
                    .positives(List.of())
                    .risks(List.of("미국 실시간 가격 또는 재무 데이터 payload가 비어 있습니다."))
                    .build();
        }

        int score = 50;
        List<String> positives = new ArrayList<>();
        List<String> risks = new ArrayList<>();

        // US는 TTM/market metrics 기반으로 해석한다. / Use provider-native TTM metrics for deterministic scoring.
        if (isPositive(financialSummary.getProfitMargin())) {
            if (financialSummary.getProfitMargin().compareTo(BigDecimal.valueOf(10)) >= 0) {
                score += 15;
                positives.add("이익률이 10% 이상입니다.");
            } else {
                score += 8;
                positives.add("이익률이 플러스입니다.");
            }
        } else {
            score -= 15;
            risks.add("이익률이 플러스가 아닙니다.");
        }

        if (isPositive(financialSummary.getReturnOnEquity())) {
            if (financialSummary.getReturnOnEquity().compareTo(BigDecimal.valueOf(12)) >= 0) {
                score += 12;
                positives.add("ROE가 12% 이상입니다.");
            } else {
                score += 6;
                positives.add("ROE가 플러스입니다.");
            }
        } else {
            score -= 10;
            risks.add("ROE가 플러스가 아닙니다.");
        }

        BigDecimal growth = financialSummary.getRevenueGrowthRate();
        if (growth != null) {
            if (growth.compareTo(BigDecimal.valueOf(10)) >= 0) {
                score += 10;
                positives.add("매출 성장률이 10% 이상입니다.");
            } else if (growth.compareTo(BigDecimal.ZERO) >= 0) {
                score += 5;
                positives.add("매출이 성장하고 있습니다.");
            } else {
                score -= 10;
                risks.add("매출 성장률이 음수입니다.");
            }
        } else {
            risks.add("매출 성장률 지표가 제공되지 않았습니다.");
        }

        BigDecimal per = financialSummary.getPer();
        if (per != null) {
            if (per.compareTo(BigDecimal.valueOf(35)) > 0) {
                score -= 5;
                risks.add("PER이 35를 초과합니다.");
            } else if (per.compareTo(BigDecimal.ZERO) > 0 && per.compareTo(BigDecimal.valueOf(25)) <= 0) {
                score += 5;
                positives.add("PER이 무난한 범위에 있습니다.");
            }
        }

        if (isPositive(financialSummary.getEbitda())) {
            score += 8;
            positives.add("EBITDA가 플러스입니다.");
        } else {
            score -= 8;
            risks.add("EBITDA가 플러스가 아닙니다.");
        }

        score = Math.max(0, Math.min(100, score));
        String signal = score >= 70 ? "POSITIVE" : (score >= 45 ? "NEUTRAL" : "CAUTION");

        return InvestAssistantDto.Opinion.builder()
                .signal(signal)
                .score(score)
                .summary(buildUsSummary(signal))
                .positives(positives)
                .risks(risks)
                .build();
    }

    private String buildUsSummary(String signal) {
        if ("POSITIVE".equals(signal)) {
            return "미국 공급자 지표상 수익성과 성장성은 양호하지만, 밸류에이션과 최근 이슈는 추가 점검이 필요합니다.";
        }
        if ("NEUTRAL".equals(signal)) {
            return "미국 공급자 지표가 혼재되어 있어 진입 전 가격 흐름, 기술지표, 최근 뉴스를 함께 봐야 합니다.";
        }
        return "미국 공급자 지표에서 수익성 또는 성장성 주의 신호가 보여 밸류에이션, 추세, 최근 이슈를 먼저 점검하는 편이 좋습니다.";
    }

    public InvestAssistantV3Dto.Recommendation buildRecommendation(
            InvestMarket market,
            InvestAssistantDto.FinancialSummary financialSummary,
            InvestAssistantDto.PriceSnapshot priceSnapshot,
            InvestAssistantV2Dto.TechnicalIndicators technicalIndicators,
            List<InvestAssistantV2Dto.NewsIssue> newsIssues,
            InvestAssistantV3Dto.EtfProfile etfProfile) {
        List<InvestAssistantV3Dto.FactorScore> factors = new ArrayList<>();
        factors.add(buildFundamentalFactor(market, financialSummary));
        factors.add(buildGrowthFactor(financialSummary));
        factors.add(buildValuationFactor(market, financialSummary));
        factors.add(buildMomentumFactor(priceSnapshot, technicalIndicators));
        factors.add(buildSentimentFactor(newsIssues));
        if (Boolean.TRUE.equals(etfProfile == null ? null : etfProfile.getEtf())) {
            factors.add(buildEtfFactor(etfProfile, newsIssues));
        }

        List<InvestAssistantV3Dto.FactorScore> usableFactors = factors.stream()
                .filter(item -> item.getScore() != null)
                .toList();

        int weightedScore = weightedScore(usableFactors);
        int confidence = resolveConfidence(usableFactors);
        int neutralPercent = clampInt(15, 55 - (Math.abs(weightedScore - 50) / 2) + ((100 - confidence) / 4), 60);
        int remaining = 100 - neutralPercent;
        int buyPercent = (int) Math.round(remaining * (weightedScore / 100.0));
        int sellPercent = 100 - neutralPercent - buyPercent;

        String signal = buyPercent >= Math.max(neutralPercent, sellPercent)
                ? "BUY"
                : (sellPercent > buyPercent ? "SELL" : "NEUTRAL");

        List<String> reasons = usableFactors.stream()
                .filter(item -> "POSITIVE".equals(item.getSignal()))
                .sorted(Comparator.comparing(InvestAssistantV3Dto.FactorScore::getWeight).reversed())
                .map(InvestAssistantV3Dto.FactorScore::getSummary)
                .limit(4)
                .toList();

        List<String> risks = usableFactors.stream()
                .filter(item -> "NEGATIVE".equals(item.getSignal()))
                .sorted(Comparator.comparing(InvestAssistantV3Dto.FactorScore::getWeight).reversed())
                .map(InvestAssistantV3Dto.FactorScore::getSummary)
                .limit(4)
                .toList();

        return InvestAssistantV3Dto.Recommendation.builder()
                .buyPercent(buyPercent)
                .neutralPercent(neutralPercent)
                .sellPercent(sellPercent)
                .confidence(confidence)
                .signal(signal)
                .summary(buildRecommendationSummary(signal, confidence, reasons.size(), risks.size()))
                .reasons(reasons)
                .risks(risks)
                .factors(factors)
                .build();
    }

    private InvestAssistantV3Dto.FactorScore buildFundamentalFactor(InvestMarket market, InvestAssistantDto.FinancialSummary summary) {
        if (summary == null) {
            return missingFactor("fundamentals", "기초체력", 25, "재무 요약 데이터가 없습니다.");
        }

        int score = 50;
        if (market == InvestMarket.US) {
            score += isPositive(summary.getProfitMargin()) ? 12 : -12;
            score += isPositive(summary.getReturnOnEquity()) ? 10 : -10;
            score += isPositive(summary.getEbitda()) ? 8 : -8;
        } else {
            score += isPositive(summary.getOperatingIncome()) ? 12 : -12;
            score += isPositive(summary.getNetIncome()) ? 10 : -10;
            score += isPositive(summary.getTotalEquity()) ? 8 : -8;
        }
        return scoredFactor("fundamentals", "기초체력", 25, score,
                "핵심 수익성과 재무 안정성은 " + describeSignal(score) + " 수준입니다.");
    }

    private InvestAssistantV3Dto.FactorScore buildGrowthFactor(InvestAssistantDto.FinancialSummary summary) {
        if (summary == null || summary.getRevenueGrowthRate() == null) {
            return missingFactor("growth", "성장성", 20, "매출 성장률 데이터가 없습니다.");
        }

        BigDecimal growth = summary.getRevenueGrowthRate();
        int score = 50;
        if (growth.compareTo(BigDecimal.valueOf(20)) >= 0) {
            score = 85;
        } else if (growth.compareTo(BigDecimal.TEN) >= 0) {
            score = 72;
        } else if (growth.compareTo(BigDecimal.ZERO) >= 0) {
            score = 58;
        } else if (growth.compareTo(BigDecimal.valueOf(-10)) > 0) {
            score = 40;
        } else {
            score = 25;
        }

        return scoredFactor("growth", "성장성", 20, score,
                "매출 성장률 추이는 " + summarizePercent(summary.getRevenueGrowthRate()) + "입니다.");
    }

    private InvestAssistantV3Dto.FactorScore buildValuationFactor(InvestMarket market, InvestAssistantDto.FinancialSummary summary) {
        if (summary == null || summary.getPer() == null) {
            return missingFactor("valuation", "밸류에이션", 15, "PER 기반 밸류에이션 데이터가 없습니다.");
        }

        BigDecimal per = summary.getPer();
        int score;
        if (per.compareTo(BigDecimal.ZERO) <= 0) {
            score = 30;
        } else if (per.compareTo(BigDecimal.valueOf(market == InvestMarket.US ? 18 : 12)) <= 0) {
            score = 78;
        } else if (per.compareTo(BigDecimal.valueOf(market == InvestMarket.US ? 28 : 18)) <= 0) {
            score = 60;
        } else if (per.compareTo(BigDecimal.valueOf(market == InvestMarket.US ? 40 : 25)) <= 0) {
            score = 42;
        } else {
            score = 28;
        }

        return scoredFactor("valuation", "밸류에이션", 15, score,
                "현재 PER은 " + summary.getPer().stripTrailingZeros().toPlainString() + "입니다.");
    }

    private InvestAssistantV3Dto.FactorScore buildMomentumFactor(
            InvestAssistantDto.PriceSnapshot priceSnapshot,
            InvestAssistantV2Dto.TechnicalIndicators indicators) {
        if (priceSnapshot == null && indicators == null) {
            return missingFactor("momentum", "모멘텀", 20, "가격 및 기술지표 데이터가 없습니다.");
        }

        int score = 50;
        if (priceSnapshot != null && priceSnapshot.getChangePercent() != null) {
            BigDecimal changePercent = priceSnapshot.getChangePercent();
            if (changePercent.compareTo(BigDecimal.valueOf(3)) >= 0) {
                score += 12;
            } else if (changePercent.compareTo(BigDecimal.ZERO) > 0) {
                score += 6;
            } else if (changePercent.compareTo(BigDecimal.valueOf(-3)) <= 0) {
                score -= 12;
            } else if (changePercent.compareTo(BigDecimal.ZERO) < 0) {
                score -= 6;
            }
        }

        if (priceSnapshot != null && indicators != null && priceSnapshot.getPrice() != null) {
            if (indicators.getSma20() != null && priceSnapshot.getPrice().compareTo(indicators.getSma20()) > 0) {
                score += 8;
            }
            if (indicators.getSma50() != null && priceSnapshot.getPrice().compareTo(indicators.getSma50()) > 0) {
                score += 6;
            }
            if (indicators.getRsi14() != null && indicators.getRsi14().compareTo(BigDecimal.valueOf(70)) > 0) {
                score -= 8;
            } else if (indicators.getRsi14() != null && indicators.getRsi14().compareTo(BigDecimal.valueOf(35)) < 0) {
                score += 4;
            }
            if (indicators.getMacdHistogram() != null && indicators.getMacdHistogram().compareTo(BigDecimal.ZERO) > 0) {
                score += 5;
            }
        }

        return scoredFactor("momentum", "모멘텀", 20, score,
                "가격 흐름과 기술적 추세는 " + describeSignal(score) + " 수준입니다.");
    }

    private InvestAssistantV3Dto.FactorScore buildSentimentFactor(List<InvestAssistantV2Dto.NewsIssue> newsIssues) {
        if (newsIssues == null || newsIssues.isEmpty()) {
            return missingFactor("sentiment", "뉴스 감성", 20, "최근 뉴스 감성 데이터가 없습니다.");
        }

        BigDecimal total = BigDecimal.ZERO;
        int counted = 0;
        for (InvestAssistantV2Dto.NewsIssue issue : newsIssues) {
            if (issue.getSentimentScore() != null) {
                total = total.add(issue.getSentimentScore());
                counted++;
            }
        }
        if (counted == 0) {
            return missingFactor("sentiment", "뉴스 감성", 20, "최근 기사에 감성 점수가 없습니다.");
        }

        BigDecimal average = total.divide(BigDecimal.valueOf(counted), 4, RoundingMode.HALF_UP);
        int score;
        if (average.compareTo(BigDecimal.valueOf(0.25)) >= 0) {
            score = 75;
        } else if (average.compareTo(BigDecimal.valueOf(0.05)) >= 0) {
            score = 60;
        } else if (average.compareTo(BigDecimal.valueOf(-0.05)) > 0) {
            score = 50;
        } else if (average.compareTo(BigDecimal.valueOf(-0.25)) > 0) {
            score = 38;
        } else {
            score = 25;
        }

        return scoredFactor("sentiment", "뉴스 감성", 20, score,
                "최근 뉴스 평균 감성 점수는 " + average.stripTrailingZeros().toPlainString() + "입니다.");
    }

    private InvestAssistantV3Dto.FactorScore buildEtfFactor(InvestAssistantV3Dto.EtfProfile etfProfile, List<InvestAssistantV2Dto.NewsIssue> newsIssues) {
        int score = 55;
        if (etfProfile.getHighlights() != null && !etfProfile.getHighlights().isEmpty()) {
            score += 8;
        }
        if (newsIssues == null || newsIssues.isEmpty()) {
            score -= 5;
        }
        return scoredFactor("etf", "ETF 구조", 10, score, etfProfile.getSummary());
    }

    private InvestAssistantV3Dto.FactorScore missingFactor(String key, String label, int weight, String summary) {
        return InvestAssistantV3Dto.FactorScore.builder()
                .key(key)
                .label(label)
                .score(null)
                .weight(weight)
                .signal("UNKNOWN")
                .summary(summary)
                .build();
    }

    private InvestAssistantV3Dto.FactorScore scoredFactor(String key, String label, int weight, int rawScore, String summary) {
        int score = clampInt(0, rawScore, 100);
        String signal = score >= 65 ? "POSITIVE" : (score >= 45 ? "NEUTRAL" : "NEGATIVE");
        return InvestAssistantV3Dto.FactorScore.builder()
                .key(key)
                .label(label)
                .score(score)
                .weight(weight)
                .signal(signal)
                .summary(summary)
                .build();
    }

    private int weightedScore(List<InvestAssistantV3Dto.FactorScore> factors) {
        int weightSum = 0;
        int scoreSum = 0;
        for (InvestAssistantV3Dto.FactorScore factor : factors) {
            weightSum += factor.getWeight();
            scoreSum += factor.getScore() * factor.getWeight();
        }
        if (weightSum == 0) {
            return 50;
        }
        return clampInt(0, Math.round((float) scoreSum / weightSum), 100);
    }

    private int resolveConfidence(List<InvestAssistantV3Dto.FactorScore> factors) {
        if (factors.isEmpty()) {
            return 20;
        }
        int weightSum = factors.stream().mapToInt(InvestAssistantV3Dto.FactorScore::getWeight).sum();
        int confidence = 35 + Math.round(weightSum * 0.55f);
        return clampInt(20, confidence, 92);
    }

    private String buildRecommendationSummary(String signal, int confidence, int reasonsCount, int risksCount) {
        return signal + " 관점이며 신뢰도는 " + confidence + "%입니다. "
                + "긍정 요인 " + reasonsCount + "개, 주의 요인 " + risksCount + "개가 반영됐습니다.";
    }

    private String describeSignal(int score) {
        if (score >= 65) {
            return "양호한";
        }
        if (score >= 45) {
            return "혼재된";
        }
        return "약한";
    }

    private String summarizePercent(BigDecimal value) {
        if (value == null) {
            return "확인 불가";
        }
        return value.stripTrailingZeros().toPlainString() + "%";
    }

    private int clampInt(int min, int value, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
