package community.invest.service;

import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import community.invest.dto.InvestAssistantV3Dto;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

@Component
public class InvestOpinionEngine {

    public InvestAssistantDto.Opinion buildOpinion(InvestMarket market, InvestAssistantDto.FinancialSummary financialSummary) {
        if (market == InvestMarket.US) {
            return buildUsOpinion(financialSummary);
        }
        return buildKrOpinion(financialSummary);
    }

    private InvestAssistantDto.Opinion buildKrOpinion(InvestAssistantDto.FinancialSummary summary) {
        if (summary == null) {
            return InvestAssistantDto.Opinion.builder()
                    .signal("INSUFFICIENT_DATA")
                    .score(0)
                    .summary("DART 재무 데이터가 없어 국내 종목 의견을 계산할 수 없습니다.")
                    .positives(List.of())
                    .risks(List.of("해당 종목의 최근 결산 재무제표를 찾지 못했습니다."))
                    .build();
        }

        List<String> positives = new ArrayList<>();
        List<String> risks = new ArrayList<>();

        if (isPositive(summary.getOperatingIncome())) {
            positives.add("영업이익이 흑자입니다.");
        } else {
            risks.add("영업이익이 적자입니다.");
        }

        if (isPositive(summary.getNetIncome())) {
            positives.add("당기순이익이 흑자입니다.");
        } else {
            risks.add("당기순이익이 적자입니다.");
        }

        BigDecimal revenueGrowthRate = summary.getRevenueGrowthRate();
        if (revenueGrowthRate != null) {
            if (revenueGrowthRate.compareTo(BigDecimal.TEN) >= 0) {
                positives.add("매출 성장률이 전년 대비 10% 이상입니다.");
            } else if (revenueGrowthRate.compareTo(BigDecimal.ZERO) >= 0) {
                positives.add("매출이 전년 대비 성장했습니다.");
            } else {
                risks.add("매출이 전년 대비 감소했습니다.");
            }
        } else {
            risks.add("매출 성장률을 계산할 최근 결산 비교 데이터가 부족합니다.");
        }

        BigDecimal debtRatio = summary.getDebtRatio();
        if (debtRatio != null) {
            if (debtRatio.compareTo(BigDecimal.valueOf(100)) <= 0) {
                positives.add("부채비율이 100% 이하입니다.");
            } else if (debtRatio.compareTo(BigDecimal.valueOf(200)) <= 0) {
                positives.add("부채비율이 관리 가능한 범위입니다.");
            } else if (debtRatio.compareTo(BigDecimal.valueOf(250)) > 0) {
                risks.add("부채비율이 250%를 초과합니다.");
            }
        }

        BigDecimal currentRatio = summary.getCurrentRatio();
        if (currentRatio != null) {
            if (currentRatio.compareTo(BigDecimal.valueOf(150)) >= 0) {
                positives.add("유동비율이 높아 단기 유동성이 안정적입니다.");
            } else if (currentRatio.compareTo(BigDecimal.valueOf(100)) >= 0) {
                positives.add("유동비율이 100% 이상입니다.");
            } else if (currentRatio.compareTo(BigDecimal.valueOf(70)) < 0) {
                risks.add("유동비율이 70% 미만이라 단기 자금 부담을 점검할 필요가 있습니다.");
            }
        }

        if (!isPositive(summary.getTotalEquity())) {
            risks.add("자본총계가 약하거나 음수일 가능성이 있습니다.");
        }

        applyKrDividendSignals(summary, positives, risks);

        int score = weightedAverageScore(
                Arrays.asList(
                        averageAvailableScores(
                                scorePositiveMetric(summary.getOperatingIncome(), 82, 24),
                                scorePositiveMetric(summary.getNetIncome(), 74, 22),
                                scoreProfitMargin(summary.getProfitMargin())
                        ),
                        averageAvailableScores(
                                scoreGrowth(summary.getRevenueGrowthRate()),
                                scoreGrowth(summary.getOperatingIncomeGrowthRate()),
                                scoreGrowth(summary.getNetIncomeGrowthRate())
                        ),
                        averageAvailableScores(
                                scoreDebtRatio(summary.getDebtRatio()),
                                scoreCurrentRatio(summary.getCurrentRatio()),
                                scorePositiveMetric(summary.getTotalEquity(), 78, 18)
                        ),
                        scoreKrDividendProfile(summary)
                ),
                List.of(35, 20, 30, 15)
        );

        String signal = score >= 70 ? "POSITIVE" : (score >= 45 ? "NEUTRAL" : "CAUTION");

        return InvestAssistantDto.Opinion.builder()
                .signal(signal)
                .score(score)
                .summary(buildKrSummary(signal, summary))
                .positives(limitList(positives, 4))
                .risks(limitList(risks, 4))
                .build();
    }

    private void applyKrDividendSignals(
            InvestAssistantDto.FinancialSummary summary,
            List<String> positives,
            List<String> risks) {
        BigDecimal dividendYield = summary.getDividendYield();
        BigDecimal dividendGrowthRate = summary.getDividendGrowthRate();
        BigDecimal payoutRatio = summary.getDividendPayoutRatio();
        BigDecimal dividendPerShare = summary.getDividendPerShare();

        if (dividendPerShare != null && dividendPerShare.compareTo(BigDecimal.ZERO) > 0) {
            positives.add("최근 결산 기준 현금배당이 확인됩니다.");
        }

        if (dividendYield != null) {
            if (dividendYield.compareTo(BigDecimal.valueOf(3)) >= 0) {
                positives.add("현재 주가 기준 배당수익률이 3% 이상입니다.");
            } else if (dividendYield.compareTo(BigDecimal.valueOf(1.5)) >= 0) {
                positives.add("현재 주가 기준 배당수익률이 안정 구간입니다.");
            }
        }

        if (dividendGrowthRate != null) {
            if (dividendGrowthRate.compareTo(BigDecimal.ZERO) > 0) {
                positives.add("주당 배당금이 전년 대비 증가했습니다.");
            } else if (dividendGrowthRate.compareTo(BigDecimal.valueOf(-10)) < 0) {
                risks.add("주당 배당금이 전년 대비 큰 폭으로 감소했습니다.");
            }
        }

        if (payoutRatio != null && payoutRatio.compareTo(BigDecimal.valueOf(70)) >= 0) {
            risks.add("현금배당성향이 높아 배당 지속 가능성을 점검할 필요가 있습니다.");
        }
    }

    private Integer scoreKrDividendProfile(InvestAssistantDto.FinancialSummary summary) {
        return averageAvailableScores(
                scoreDividendYield(summary.getDividendYield()),
                scoreDividendGrowth(summary.getDividendGrowthRate()),
                scoreDividendPayout(summary.getDividendPayoutRatio())
        );
    }

    private String buildKrSummary(String signal, InvestAssistantDto.FinancialSummary summary) {
        String dividendText = summarizeKrDividend(summary);
        if ("POSITIVE".equals(signal)) {
            return "최근 결산 기준 수익성과 재무안정성이 비교적 양호합니다. " + dividendText;
        }
        if ("NEUTRAL".equals(signal)) {
            return "재무지표는 중립 구간으로 보이며, 차트와 최신 뉴스 흐름을 함께 볼 필요가 있습니다. " + dividendText;
        }
        return "최근 결산 기준 재무 주의 신호가 보여 추가 점검이 필요합니다. " + dividendText;
    }

    private String summarizeKrDividend(InvestAssistantDto.FinancialSummary summary) {
        BigDecimal dividendYield = summary.getDividendYield();
        BigDecimal dividendGrowthRate = summary.getDividendGrowthRate();

        if (dividendYield == null && dividendGrowthRate == null) {
            return "배당 관련 해석에 필요한 데이터는 아직 제한적입니다.";
        }
        if (dividendYield != null && dividendYield.compareTo(BigDecimal.valueOf(3)) >= 0
                && dividendGrowthRate != null && dividendGrowthRate.compareTo(BigDecimal.ZERO) > 0) {
            return "현재 주가 기준 배당수익률과 배당 성장 흐름이 모두 양호합니다.";
        }
        if (dividendYield != null && dividendYield.compareTo(BigDecimal.valueOf(1.5)) >= 0) {
            return "배당수익률은 안정 구간으로 보입니다.";
        }
        if (dividendGrowthRate != null && dividendGrowthRate.compareTo(BigDecimal.ZERO) > 0) {
            return "배당 규모가 전년 대비 개선되었습니다.";
        }
        if (dividendGrowthRate != null && dividendGrowthRate.compareTo(BigDecimal.ZERO) < 0) {
            return "배당 규모가 전년보다 둔화되었는지 확인이 필요합니다.";
        }
        return "배당은 유지 중이지만 추가 해석은 보수적으로 보는 편이 좋습니다.";
    }

    private InvestAssistantDto.Opinion buildUsOpinion(InvestAssistantDto.FinancialSummary summary) {
        if (summary == null) {
            return InvestAssistantDto.Opinion.builder()
                    .signal("INSUFFICIENT_DATA")
                    .score(0)
                    .summary("미국 종목 분석에 필요한 재무 데이터가 부족합니다.")
                    .positives(List.of())
                    .risks(List.of("미국 종목 재무 또는 시세 데이터가 비어 있습니다."))
                    .build();
        }

        List<String> positives = new ArrayList<>();
        List<String> risks = new ArrayList<>();

        if (isPositive(summary.getProfitMargin())) {
            if (summary.getProfitMargin().compareTo(BigDecimal.valueOf(10)) >= 0) {
                positives.add("이익률이 10% 이상입니다.");
            } else {
                positives.add("이익률이 플러스입니다.");
            }
        } else {
            risks.add("이익률이 0 이하이거나 적자 구간입니다.");
        }

        if (isPositive(summary.getReturnOnEquity())) {
            if (summary.getReturnOnEquity().compareTo(BigDecimal.valueOf(12)) >= 0) {
                positives.add("ROE가 12% 이상입니다.");
            } else {
                positives.add("ROE가 플러스입니다.");
            }
        } else {
            risks.add("ROE가 0 이하이거나 마이너스입니다.");
        }

        BigDecimal growth = summary.getRevenueGrowthRate();
        if (growth != null) {
            if (growth.compareTo(BigDecimal.valueOf(10)) >= 0) {
                positives.add("매출 성장률이 10% 이상입니다.");
            } else if (growth.compareTo(BigDecimal.ZERO) >= 0) {
                positives.add("매출이 성장 중입니다.");
            } else {
                risks.add("매출 성장률이 마이너스입니다.");
            }
        } else {
            risks.add("매출 성장률 데이터가 충분하지 않습니다.");
        }

        BigDecimal per = summary.getPer();
        if (per != null) {
            if (per.compareTo(BigDecimal.valueOf(35)) > 0) {
                risks.add("PER이 35배를 초과합니다.");
            } else if (per.compareTo(BigDecimal.ZERO) > 0 && per.compareTo(BigDecimal.valueOf(25)) <= 0) {
                positives.add("PER이 무난한 구간입니다.");
            }
        }

        if (isPositive(summary.getEbitda())) {
            positives.add("EBITDA가 플러스입니다.");
        } else {
            risks.add("EBITDA가 취약합니다.");
        }

        int score = weightedAverageScore(
                Arrays.asList(
                        averageAvailableScores(
                                scoreProfitMargin(summary.getProfitMargin()),
                                scoreRoe(summary.getReturnOnEquity()),
                                scorePositiveMetric(summary.getEbitda(), 72, 28)
                        ),
                        averageAvailableScores(
                                scoreGrowth(summary.getRevenueGrowthRate()),
                                scoreGrowth(summary.getOperatingIncomeGrowthRate()),
                                scoreGrowth(summary.getNetIncomeGrowthRate())
                        ),
                        scorePer(summary.getPer(), InvestMarket.US),
                        averageAvailableScores(
                                scoreDebtRatio(summary.getDebtRatio()),
                                scoreCurrentRatio(summary.getCurrentRatio()),
                                scorePositiveMetric(summary.getTotalEquity(), 72, 25)
                        )
                ),
                List.of(40, 25, 20, 15)
        );

        String signal = score >= 70 ? "POSITIVE" : (score >= 45 ? "NEUTRAL" : "CAUTION");

        return InvestAssistantDto.Opinion.builder()
                .signal(signal)
                .score(score)
                .summary(buildUsSummary(signal))
                .positives(limitList(positives, 4))
                .risks(limitList(risks, 4))
                .build();
    }

    private String buildUsSummary(String signal) {
        if ("POSITIVE".equals(signal)) {
            return "미국 종목의 재무 지표상 수익성과 성장성이 비교적 양호합니다. 밸류에이션과 최신 뉴스는 함께 확인하는 편이 좋습니다.";
        }
        if ("NEUTRAL".equals(signal)) {
            return "미국 종목의 재무 지표는 중립 구간으로 보이며, 가격 흐름과 기술지표를 함께 볼 필요가 있습니다.";
        }
        return "미국 종목의 재무 지표에 주의 신호가 보여 밸류에이션과 추세를 보수적으로 볼 필요가 있습니다.";
    }

    private boolean isPositive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    private Integer scorePositiveMetric(BigDecimal value, int positiveScore, int negativeScore) {
        if (value == null) {
            return null;
        }
        return value.compareTo(BigDecimal.ZERO) > 0 ? positiveScore : negativeScore;
    }

    private Integer scoreProfitMargin(BigDecimal profitMargin) {
        if (profitMargin == null) {
            return null;
        }
        if (profitMargin.compareTo(BigDecimal.valueOf(20)) >= 0) return 88;
        if (profitMargin.compareTo(BigDecimal.valueOf(12)) >= 0) return 78;
        if (profitMargin.compareTo(BigDecimal.valueOf(6)) >= 0) return 68;
        if (profitMargin.compareTo(BigDecimal.ZERO) >= 0) return 54;
        if (profitMargin.compareTo(BigDecimal.valueOf(-5)) >= 0) return 38;
        return 22;
    }

    private Integer scoreRoe(BigDecimal roe) {
        if (roe == null) {
            return null;
        }
        if (roe.compareTo(BigDecimal.valueOf(20)) >= 0) return 88;
        if (roe.compareTo(BigDecimal.valueOf(12)) >= 0) return 78;
        if (roe.compareTo(BigDecimal.valueOf(6)) >= 0) return 66;
        if (roe.compareTo(BigDecimal.ZERO) >= 0) return 52;
        return 24;
    }

    private Integer scoreGrowth(BigDecimal growth) {
        if (growth == null) {
            return null;
        }
        if (growth.compareTo(BigDecimal.valueOf(20)) >= 0) return 86;
        if (growth.compareTo(BigDecimal.TEN) >= 0) return 76;
        if (growth.compareTo(BigDecimal.ZERO) >= 0) return 62;
        if (growth.compareTo(BigDecimal.valueOf(-10)) > 0) return 42;
        if (growth.compareTo(BigDecimal.valueOf(-20)) > 0) return 28;
        return 18;
    }

    private Integer scoreDebtRatio(BigDecimal debtRatio) {
        if (debtRatio == null) {
            return null;
        }
        if (debtRatio.compareTo(BigDecimal.valueOf(50)) <= 0) return 86;
        if (debtRatio.compareTo(BigDecimal.valueOf(100)) <= 0) return 78;
        if (debtRatio.compareTo(BigDecimal.valueOf(150)) <= 0) return 68;
        if (debtRatio.compareTo(BigDecimal.valueOf(200)) <= 0) return 56;
        if (debtRatio.compareTo(BigDecimal.valueOf(250)) <= 0) return 42;
        return 24;
    }

    private Integer scoreCurrentRatio(BigDecimal currentRatio) {
        if (currentRatio == null) {
            return null;
        }
        if (currentRatio.compareTo(BigDecimal.valueOf(200)) >= 0) return 84;
        if (currentRatio.compareTo(BigDecimal.valueOf(150)) >= 0) return 76;
        if (currentRatio.compareTo(BigDecimal.valueOf(100)) >= 0) return 66;
        if (currentRatio.compareTo(BigDecimal.valueOf(70)) >= 0) return 48;
        return 24;
    }

    private Integer scoreDividendYield(BigDecimal dividendYield) {
        if (dividendYield == null) {
            return null;
        }
        if (dividendYield.compareTo(BigDecimal.valueOf(4)) >= 0) return 84;
        if (dividendYield.compareTo(BigDecimal.valueOf(3)) >= 0) return 76;
        if (dividendYield.compareTo(BigDecimal.valueOf(1.5)) >= 0) return 62;
        if (dividendYield.compareTo(BigDecimal.ZERO) > 0) return 48;
        return 30;
    }

    private Integer scoreDividendGrowth(BigDecimal dividendGrowthRate) {
        if (dividendGrowthRate == null) {
            return null;
        }
        if (dividendGrowthRate.compareTo(BigDecimal.valueOf(10)) >= 0) return 82;
        if (dividendGrowthRate.compareTo(BigDecimal.ZERO) > 0) return 70;
        if (dividendGrowthRate.compareTo(BigDecimal.valueOf(-10)) >= 0) return 48;
        return 28;
    }

    private Integer scoreDividendPayout(BigDecimal payoutRatio) {
        if (payoutRatio == null) {
            return null;
        }
        if (payoutRatio.compareTo(BigDecimal.valueOf(20)) < 0) return 60;
        if (payoutRatio.compareTo(BigDecimal.valueOf(60)) <= 0) return 76;
        if (payoutRatio.compareTo(BigDecimal.valueOf(80)) <= 0) return 58;
        return 34;
    }

    private Integer scorePer(BigDecimal per, InvestMarket market) {
        if (per == null) {
            return null;
        }
        if (per.compareTo(BigDecimal.ZERO) <= 0) return 28;
        if (per.compareTo(BigDecimal.valueOf(market == InvestMarket.US ? 15 : 10)) <= 0) return 84;
        if (per.compareTo(BigDecimal.valueOf(market == InvestMarket.US ? 22 : 15)) <= 0) return 72;
        if (per.compareTo(BigDecimal.valueOf(market == InvestMarket.US ? 30 : 20)) <= 0) return 58;
        if (per.compareTo(BigDecimal.valueOf(market == InvestMarket.US ? 45 : 28)) <= 0) return 42;
        return 26;
    }

    private Integer averageAvailableScores(Integer... scores) {
        int total = 0;
        int count = 0;
        for (Integer score : scores) {
            if (score == null) {
                continue;
            }
            total += score;
            count += 1;
        }
        if (count == 0) {
            return null;
        }
        return Math.round((float) total / count);
    }

    private int weightedAverageScore(List<Integer> scores, List<Integer> weights) {
        int weightedSum = 0;
        int appliedWeight = 0;
        for (int index = 0; index < Math.min(scores.size(), weights.size()); index += 1) {
            Integer score = scores.get(index);
            Integer weight = weights.get(index);
            if (score == null || weight == null || weight <= 0) {
                continue;
            }
            weightedSum += score * weight;
            appliedWeight += weight;
        }
        if (appliedWeight == 0) {
            return 50;
        }
        return clampInt(0, Math.round((float) weightedSum / appliedWeight), 100);
    }

    public InvestAssistantV3Dto.Recommendation buildRecommendation(
            InvestMarket market,
            InvestAssistantDto.FinancialSummary financialSummary,
            InvestAssistantDto.PriceSnapshot priceSnapshot,
            InvestAssistantV2Dto.TechnicalIndicators technicalIndicators,
            List<InvestAssistantV2Dto.NewsIssue> newsIssues,
            InvestAssistantV3Dto.EtfProfile etfProfile,
            InvestAssistantV3Dto.PriceRiskSnapshot priceRiskSnapshot,
            InvestAssistantV3Dto.RiskAdjustedReturnSnapshot riskAdjustedReturnSnapshot,
            InvestAssistantV3Dto.StrategyBacktestSnapshot strategyBacktestSnapshot,
            InvestAssistantV3Dto.ScenarioStressSnapshot scenarioStressSnapshot) {
        List<InvestAssistantV3Dto.FactorScore> factors = new ArrayList<>();
        factors.add(buildFundamentalFactor(market, financialSummary));
        factors.add(buildGrowthFactor(financialSummary));
        factors.add(buildValuationFactor(market, financialSummary));
        factors.add(buildMomentumFactor(priceSnapshot, technicalIndicators));
        factors.add(buildPriceRiskFactor(priceRiskSnapshot));
        factors.add(buildRiskAdjustedReturnFactor(riskAdjustedReturnSnapshot));
        factors.add(buildScenarioStressFactor(scenarioStressSnapshot));
        factors.add(buildStrategyBacktestFactor(strategyBacktestSnapshot));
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
                "이익과 재무안정성은 " + describeSignal(score) + " 수준입니다.");
    }

    private InvestAssistantV3Dto.FactorScore buildGrowthFactor(InvestAssistantDto.FinancialSummary summary) {
        if (summary == null || summary.getRevenueGrowthRate() == null) {
            return missingFactor("growth", "성장성", 20, "매출 성장률 데이터가 없습니다.");
        }

        BigDecimal growth = summary.getRevenueGrowthRate();
        int score;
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
                "현재 PER은 " + summary.getPer().stripTrailingZeros().toPlainString() + "배입니다.");
    }

    private InvestAssistantV3Dto.FactorScore buildMomentumFactor(
            InvestAssistantDto.PriceSnapshot priceSnapshot,
            InvestAssistantV2Dto.TechnicalIndicators indicators) {
        if (priceSnapshot == null && indicators == null) {
            return missingFactor("momentum", "모멘텀", 20, "가격 또는 기술지표 데이터가 없습니다.");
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
                "가격 흐름과 기술 추세는 " + describeSignal(score) + " 수준입니다.");
    }

    private InvestAssistantV3Dto.FactorScore buildPriceRiskFactor(InvestAssistantV3Dto.PriceRiskSnapshot riskSnapshot) {
        if (riskSnapshot == null || riskSnapshot.getRiskScore() == null) {
            return missingFactor("price_risk", "가격 리스크", 15, "일봉 기반 변동성, 최대 낙폭, VaR 데이터가 없습니다.");
        }

        List<String> details = new ArrayList<>();
        if (riskSnapshot.getAnnualizedVolatility() != null) {
            details.add("연 변동성 " + summarizePercent(riskSnapshot.getAnnualizedVolatility()));
        }
        if (riskSnapshot.getMaxDrawdown() != null) {
            details.add("최대 낙폭 " + summarizePercent(riskSnapshot.getMaxDrawdown()));
        }
        if (riskSnapshot.getDailyValueAtRisk95() != null) {
            details.add("일간 VaR " + summarizePercent(riskSnapshot.getDailyValueAtRisk95()));
        }

        String summary = details.isEmpty()
                ? "가격 리스크 점수는 " + riskSnapshot.getRiskScore() + "점입니다."
                : String.join(", ", details) + " 기준 리스크 점수는 " + riskSnapshot.getRiskScore() + "점입니다.";
        return scoredFactor("price_risk", "가격 리스크", 15, riskSnapshot.getRiskScore(), summary);
    }

    private InvestAssistantV3Dto.FactorScore buildRiskAdjustedReturnFactor(InvestAssistantV3Dto.RiskAdjustedReturnSnapshot snapshot) {
        if (snapshot == null || snapshot.getEfficiencyScore() == null) {
            return missingFactor("risk_adjusted_return", "위험 대비 수익", 10, "Sharpe, Sortino, Calmar 기반 위험 대비 수익 데이터가 없습니다.");
        }

        List<String> details = new ArrayList<>();
        if (snapshot.getSharpeRatio() != null) {
            details.add("Sharpe " + snapshot.getSharpeRatio().stripTrailingZeros().toPlainString());
        }
        if (snapshot.getSortinoRatio() != null) {
            details.add("Sortino " + snapshot.getSortinoRatio().stripTrailingZeros().toPlainString());
        }
        if (snapshot.getCalmarRatio() != null) {
            details.add("Calmar " + snapshot.getCalmarRatio().stripTrailingZeros().toPlainString());
        }
        if (snapshot.getAnnualizedReturn() != null) {
            details.add("연환산 수익률 " + summarizePercent(snapshot.getAnnualizedReturn()));
        }

        String summary = details.isEmpty()
                ? "위험 대비 수익 효율 점수는 " + snapshot.getEfficiencyScore() + "점입니다."
                : String.join(", ", details) + " 기준 효율 점수는 " + snapshot.getEfficiencyScore() + "점입니다.";
        return scoredFactor("risk_adjusted_return", "위험 대비 수익", 10, snapshot.getEfficiencyScore(), summary);
    }

    private InvestAssistantV3Dto.FactorScore buildScenarioStressFactor(InvestAssistantV3Dto.ScenarioStressSnapshot stressSnapshot) {
        if (stressSnapshot == null || stressSnapshot.getCases() == null || stressSnapshot.getCases().isEmpty()) {
            return missingFactor("scenario_stress", "손실 시나리오", 10, "과거 최악 손실 구간 데이터가 없습니다.");
        }

        String riskLabel = stressSnapshot.getRiskLabel() == null ? "UNAVAILABLE" : stressSnapshot.getRiskLabel();
        int score;
        if ("LOW".equals(riskLabel)) {
            score = 76;
        } else if ("MEDIUM".equals(riskLabel)) {
            score = 56;
        } else if ("HIGH".equals(riskLabel)) {
            score = 34;
        } else {
            score = 50;
        }

        InvestAssistantV3Dto.ScenarioStressCase target = stressSnapshot.getCases().stream()
                .filter(item -> item.getHorizonTradingDays() != null && item.getHorizonTradingDays() == 20)
                .findFirst()
                .orElse(stressSnapshot.getCases().get(stressSnapshot.getCases().size() - 1));
        String summary = target.getHorizon()
                + " 최악 구간 "
                + summarizePercent(target.getWorstReturn())
                + " 기준 손실 시나리오 리스크는 "
                + riskLabel
                + "입니다.";
        return scoredFactor("scenario_stress", "손실 시나리오", 10, score, summary);
    }

    private InvestAssistantV3Dto.FactorScore buildStrategyBacktestFactor(InvestAssistantV3Dto.StrategyBacktestSnapshot backtestSnapshot) {
        if (backtestSnapshot == null || backtestSnapshot.getStrategyReturn() == null || backtestSnapshot.getBenchmarkReturn() == null) {
            return missingFactor("strategy_backtest", "전략 검증", 10, "일봉 기반 추세 전략 백테스트 데이터가 없습니다.");
        }

        BigDecimal returnGap = backtestSnapshot.getStrategyReturn().subtract(backtestSnapshot.getBenchmarkReturn());
        int score = 50;
        if ("OUTPERFORMED".equals(backtestSnapshot.getSignal())) {
            score += 18;
        } else if ("UNDERPERFORMED".equals(backtestSnapshot.getSignal())) {
            score -= 18;
        }
        if (returnGap.compareTo(BigDecimal.valueOf(8)) >= 0) {
            score += 8;
        } else if (returnGap.compareTo(BigDecimal.valueOf(-8)) <= 0) {
            score -= 8;
        }
        if (backtestSnapshot.getStrategyMaxDrawdown() != null && backtestSnapshot.getBenchmarkMaxDrawdown() != null
                && backtestSnapshot.getStrategyMaxDrawdown().compareTo(backtestSnapshot.getBenchmarkMaxDrawdown()) > 0) {
            score += 6;
        }

        String summary = "SMA20/SMA60 추세 필터 수익률 "
                + summarizePercent(backtestSnapshot.getStrategyReturn())
                + ", 단순 보유 "
                + summarizePercent(backtestSnapshot.getBenchmarkReturn())
                + "입니다.";
        return scoredFactor("strategy_backtest", "전략 검증", 10, score, summary);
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
            return missingFactor("sentiment", "뉴스 감성", 20, "최근 기사 감성 점수가 없습니다.");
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
                + "긍정 요인 " + reasonsCount + "개와 주의 요인 " + risksCount + "개가 반영되었습니다.";
    }

    private String describeSignal(int score) {
        if (score >= 65) {
            return "양호한";
        }
        if (score >= 45) {
            return "중립적인";
        }
        return "주의가 필요한";
    }

    private String summarizePercent(BigDecimal value) {
        if (value == null) {
            return "확인 불가";
        }
        return value.stripTrailingZeros().toPlainString() + "%";
    }

    private List<String> limitList(List<String> source, int size) {
        if (source.size() <= size) {
            return source;
        }
        return new ArrayList<>(source.subList(0, size));
    }

    private int clampInt(int min, int value, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
