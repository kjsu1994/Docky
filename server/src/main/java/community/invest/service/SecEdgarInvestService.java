package community.invest.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.common.http.ExternalApiResponseReader;
import community.common.http.ExternalApiRestTemplateFactory;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.config.InvestProperties;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import community.invest.dto.InvestAssistantV3Dto;
import community.invest.dto.InvestChartDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
@RequiredArgsConstructor
public class SecEdgarInvestService {

    private static final List<String> ANNUAL_FORMS = List.of("10-K", "10-K/A", "20-F", "20-F/A", "40-F", "40-F/A");
    private static final List<String> REVENUE_CONCEPTS = List.of("RevenueFromContractWithCustomerExcludingAssessedTax", "SalesRevenueNet");
    private static final List<String> OPERATING_INCOME_CONCEPTS = List.of("OperatingIncomeLoss");
    private static final List<String> NET_INCOME_CONCEPTS = List.of("NetIncomeLoss");
    private static final List<String> TOTAL_ASSETS_CONCEPTS = List.of("Assets");
    private static final List<String> TOTAL_LIABILITIES_CONCEPTS = List.of("Liabilities");
    private static final List<String> TOTAL_EQUITY_CONCEPTS = List.of(
            "StockholdersEquityIncludingPortionAttributableToNoncontrollingInterest",
            "StockholdersEquity");
    private static final List<String> CURRENT_ASSETS_CONCEPTS = List.of("AssetsCurrent");
    private static final List<String> CURRENT_LIABILITIES_CONCEPTS = List.of("LiabilitiesCurrent");
    private static final List<String> EPS_CONCEPTS = List.of("EarningsPerShareDiluted", "EarningsPerShareBasic");
    private static final List<String> SHARES_OUTSTANDING_CONCEPTS = List.of(
            "EntityCommonStockSharesOutstanding",
            "CommonStockSharesOutstanding");
    private static final List<String> DIVIDEND_PER_SHARE_CONCEPTS = List.of(
            "CommonStockDividendsPerShareDeclared",
            "CommonStockDividendsPerShareCashPaid",
            "CommonStockDividendsPerShareDeclaredAndPaid");
    private static final LocalDate TECHNICAL_LOOKBACK_START = LocalDate.now().minusMonths(18);
    private static final int CONNECT_TIMEOUT_MS = 2_000;
    private static final int READ_TIMEOUT_MS = 8_000;
    private static final long PROFILE_CACHE_TTL_MILLIS = 10 * 60 * 1000L;
    private static final int PROFILE_CACHE_MAX_SIZE = 128;
    private static final int SEC_JSON_MAX_BYTES = 24 * 1024 * 1024;

    private final InvestProperties investProperties;
    private final ObjectMapper objectMapper;
    private final KisInvestPriceService kisInvestPriceService;
    private final RestTemplate restTemplate = ExternalApiRestTemplateFactory.create(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS);
    private final Map<String, TickerRecord> tickerCache = new ConcurrentHashMap<>();
    private final Map<String, CachedProfile> profileCache = new ConcurrentHashMap<>();
    private final Map<String, Object> profileLoadLocks = new ConcurrentHashMap<>();
    private volatile boolean tickerLoaded;

    public UsProfilePayload getCompanyProfile(String rawSymbol) {
        String symbol = normalizeSymbol(rawSymbol);
        long nowMillis = System.currentTimeMillis();
        CachedProfile cached = profileCache.get(symbol);
        if (isFresh(cached, nowMillis)) {
            return cached.payload;
        }

        Object loadLock = profileLoadLocks.computeIfAbsent(symbol, key -> new Object());
        try {
            synchronized (loadLock) {
                nowMillis = System.currentTimeMillis();
                cached = profileCache.get(symbol);
                if (isFresh(cached, nowMillis)) {
                    return cached.payload;
                }

                UsProfilePayload payload = loadCompanyProfile(symbol);
                cacheProfile(symbol, payload, System.currentTimeMillis());
                return payload;
            }
        } finally {
            profileLoadLocks.remove(symbol, loadLock);
        }
    }

    private UsProfilePayload loadCompanyProfile(String symbol) {
        TickerRecord tickerRecord = resolveTickerRecord(symbol);
        String cik = padCik(tickerRecord.getCik());

        JsonNode submissions = getJsonNode(investProperties.getUs().getSec().getDataBaseUrl()
                + "/submissions/CIK" + cik + ".json");
        JsonNode companyFacts = getJsonNode(investProperties.getUs().getSec().getDataBaseUrl()
                + "/api/xbrl/companyfacts/CIK" + cik + ".json");

        InvestAssistantV2Dto.AssetOverview overview = buildAssetOverview(submissions, tickerRecord);
        InvestAssistantV3Dto.DividendSnapshot dividendSnapshot = buildDividendSnapshot(companyFacts);
        BigDecimal sharesOutstanding = latestAnnualFactValue(companyFacts, "dei", SHARES_OUTSTANDING_CONCEPTS);
        InvestAssistantDto.FinancialSummary financialSummary = buildFinancialSummary(companyFacts, dividendSnapshot);

        return UsProfilePayload.builder()
                .symbol(symbol)
                .companyName(text(submissions, "name", tickerRecord.getCompanyName()))
                .overview(overview)
                .financialSummary(financialSummary)
                .dividendSnapshot(dividendSnapshot)
                .sharesOutstanding(sharesOutstanding)
                .build();
    }

    private boolean isFresh(CachedProfile cached, long nowMillis) {
        return cached != null && cached.expiresAtMillis > nowMillis;
    }

    private void cacheProfile(String symbol, UsProfilePayload payload, long nowMillis) {
        profileCache.entrySet().removeIf(entry -> !isFresh(entry.getValue(), nowMillis));
        if (profileCache.size() >= PROFILE_CACHE_MAX_SIZE && !profileCache.containsKey(symbol)) {
            profileCache.clear();
        }
        profileCache.put(symbol, new CachedProfile(payload, nowMillis + PROFILE_CACHE_TTL_MILLIS));
    }

    public InvestAssistantV2Dto.TechnicalIndicators getTechnicalIndicators(String rawSymbol) {
        if (!kisInvestPriceService.isConfigured()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_PROVIDER_NOT_CONFIGURED,
                    "미국 가격 및 기술지표 조회에는 KIS_APP_KEY/KIS_APP_SECRET 설정이 필요합니다.");
        }

        List<InvestChartDto.CandlePoint> candles = kisInvestPriceService.getOverseasDailyCandles(normalizeSymbol(rawSymbol), TECHNICAL_LOOKBACK_START);
        if (candles == null || candles.isEmpty()) {
            return InvestAssistantV2Dto.TechnicalIndicators.builder().build();
        }

        List<BigDecimal> closes = candles.stream()
                .sorted(Comparator.comparing(InvestChartDto.CandlePoint::getTradingDate).reversed())
                .map(InvestChartDto.CandlePoint::getClose)
                .filter(value -> value != null)
                .toList();

        UsTechnicalIndicatorCalculator.Indicators indicators = UsTechnicalIndicatorCalculator.calculate(closes);
        return InvestAssistantV2Dto.TechnicalIndicators.builder()
                .sma20(indicators.getSma20())
                .sma50(indicators.getSma50())
                .sma200(indicators.getSma200())
                .rsi14(indicators.getRsi14())
                .macd(indicators.getMacd())
                .macdSignal(indicators.getMacdSignal())
                .macdHistogram(indicators.getMacdHistogram())
                .build();
    }

    public InvestAssistantDto.FinancialSummary enrichFinancialSummary(
            UsProfilePayload profile,
            InvestAssistantDto.PriceSnapshot priceSnapshot) {
        if (profile == null || profile.getFinancialSummary() == null) {
            return null;
        }

        InvestAssistantDto.FinancialSummary summary = profile.getFinancialSummary();
        BigDecimal marketCap = null;
        BigDecimal per = null;
        if (priceSnapshot != null && priceSnapshot.getPrice() != null) {
            if (profile.getSharesOutstanding() != null) {
                marketCap = priceSnapshot.getPrice()
                        .multiply(profile.getSharesOutstanding())
                        .setScale(4, RoundingMode.HALF_UP);
            }
            if (summary.getEps() != null && summary.getEps().compareTo(BigDecimal.ZERO) != 0) {
                per = priceSnapshot.getPrice().divide(summary.getEps(), 4, RoundingMode.HALF_UP);
            }
        }

        BigDecimal dividendYield = profile.getDividendSnapshot() == null
                ? summary.getDividendYield()
                : computeDividendYield(profile.getDividendSnapshot().getDividendPerShare(), priceSnapshot, summary.getDividendYield());
        BigDecimal dividendPayoutRatio = summary.getDividendPayoutRatio();
        if (dividendPayoutRatio == null
                && profile.getDividendSnapshot() != null
                && profile.getDividendSnapshot().getDividendPerShare() != null
                && summary.getEps() != null
                && summary.getEps().compareTo(BigDecimal.ZERO) > 0) {
            dividendPayoutRatio = profile.getDividendSnapshot().getDividendPerShare()
                    .multiply(BigDecimal.valueOf(100))
                    .divide(summary.getEps(), 4, RoundingMode.HALF_UP);
        }

        return InvestAssistantDto.FinancialSummary.builder()
                .source(summary.getSource())
                .businessYear(summary.getBusinessYear())
                .reportCode(summary.getReportCode())
                .revenue(summary.getRevenue())
                .operatingIncome(summary.getOperatingIncome())
                .netIncome(summary.getNetIncome())
                .totalAssets(summary.getTotalAssets())
                .totalLiabilities(summary.getTotalLiabilities())
                .totalEquity(summary.getTotalEquity())
                .currentAssets(summary.getCurrentAssets())
                .currentLiabilities(summary.getCurrentLiabilities())
                .debtRatio(summary.getDebtRatio())
                .currentRatio(summary.getCurrentRatio())
                .revenueGrowthRate(summary.getRevenueGrowthRate())
                .operatingIncomeGrowthRate(summary.getOperatingIncomeGrowthRate())
                .netIncomeGrowthRate(summary.getNetIncomeGrowthRate())
                .currency(summary.getCurrency())
                .marketCap(marketCap)
                .per(per)
                .eps(summary.getEps())
                .ebitda(summary.getEbitda())
                .profitMargin(summary.getProfitMargin())
                .returnOnEquity(summary.getReturnOnEquity())
                .dividendPerShare(profile.getDividendSnapshot() == null ? summary.getDividendPerShare() : profile.getDividendSnapshot().getDividendPerShare())
                .dividendYield(dividendYield)
                .dividendGrowthRate(profile.getDividendSnapshot() == null ? summary.getDividendGrowthRate() : profile.getDividendSnapshot().getDividendGrowthRate())
                .dividendPayoutRatio(dividendPayoutRatio)
                .build();
    }

    public InvestAssistantV3Dto.DividendSnapshot enrichDividendSnapshot(
            UsProfilePayload profile,
            InvestAssistantDto.PriceSnapshot priceSnapshot) {
        if (profile == null || profile.getDividendSnapshot() == null) {
            return null;
        }

        InvestAssistantV3Dto.DividendSnapshot snapshot = profile.getDividendSnapshot();
        return InvestAssistantV3Dto.DividendSnapshot.builder()
                .dividendPerShare(snapshot.getDividendPerShare())
                .dividendYield(computeDividendYield(snapshot.getDividendPerShare(), priceSnapshot, snapshot.getDividendYield()))
                .dividendGrowthRate(snapshot.getDividendGrowthRate())
                .dividendPayoutRatio(snapshot.getDividendPayoutRatio())
                .dividendLabel(snapshot.getDividendLabel())
                .history(snapshot.getHistory())
                .build();
    }

    private InvestAssistantV2Dto.AssetOverview buildAssetOverview(JsonNode submissions, TickerRecord tickerRecord) {
        JsonNode exchanges = submissions.path("exchanges");
        String exchange = exchanges.isArray() && exchanges.size() > 0 ? exchanges.get(0).asText() : "US";
        String sicDescription = text(submissions, "sicDescription", null);

        return InvestAssistantV2Dto.AssetOverview.builder()
                .source("SEC_EDGAR")
                .exchange(exchange)
                .currency("USD")
                .sector(null)
                .industry(sicDescription)
                .description("SEC EDGAR 공시 프로필: " + tickerRecord.getCompanyName())
                .build();
    }

    private InvestAssistantDto.FinancialSummary buildFinancialSummary(
            JsonNode companyFacts,
            InvestAssistantV3Dto.DividendSnapshot dividendSnapshot) {
        AnnualFact revenue = latestAnnualFact(companyFacts, "us-gaap", REVENUE_CONCEPTS);
        AnnualFact revenuePrevious = previousAnnualFact(companyFacts, "us-gaap", REVENUE_CONCEPTS);
        AnnualFact operatingIncome = latestAnnualFact(companyFacts, "us-gaap", OPERATING_INCOME_CONCEPTS);
        AnnualFact operatingIncomePrevious = previousAnnualFact(companyFacts, "us-gaap", OPERATING_INCOME_CONCEPTS);
        AnnualFact netIncome = latestAnnualFact(companyFacts, "us-gaap", NET_INCOME_CONCEPTS);
        AnnualFact netIncomePrevious = previousAnnualFact(companyFacts, "us-gaap", NET_INCOME_CONCEPTS);
        BigDecimal totalAssets = latestAnnualFactValue(companyFacts, "us-gaap", TOTAL_ASSETS_CONCEPTS);
        BigDecimal totalLiabilities = latestAnnualFactValue(companyFacts, "us-gaap", TOTAL_LIABILITIES_CONCEPTS);
        BigDecimal totalEquity = latestAnnualFactValue(companyFacts, "us-gaap", TOTAL_EQUITY_CONCEPTS);
        BigDecimal currentAssets = latestAnnualFactValue(companyFacts, "us-gaap", CURRENT_ASSETS_CONCEPTS);
        BigDecimal currentLiabilities = latestAnnualFactValue(companyFacts, "us-gaap", CURRENT_LIABILITIES_CONCEPTS);
        BigDecimal eps = latestAnnualFactValue(companyFacts, "us-gaap", EPS_CONCEPTS);

        BigDecimal profitMargin = percentRatio(netIncome == null ? null : netIncome.getValue(), revenue == null ? null : revenue.getValue());
        BigDecimal returnOnEquity = percentRatio(netIncome == null ? null : netIncome.getValue(), totalEquity);

        return InvestAssistantDto.FinancialSummary.builder()
                .source("SEC_EDGAR")
                .businessYear(resolveBusinessYear(revenue, operatingIncome, netIncome))
                .reportCode("10-K")
                .revenue(revenue == null ? null : revenue.getValue())
                .operatingIncome(operatingIncome == null ? null : operatingIncome.getValue())
                .netIncome(netIncome == null ? null : netIncome.getValue())
                .totalAssets(totalAssets)
                .totalLiabilities(totalLiabilities)
                .totalEquity(totalEquity)
                .currentAssets(currentAssets)
                .currentLiabilities(currentLiabilities)
                .debtRatio(percentRatio(totalLiabilities, totalEquity))
                .currentRatio(percentRatio(currentAssets, currentLiabilities))
                .revenueGrowthRate(growthRate(revenue == null ? null : revenue.getValue(), revenuePrevious == null ? null : revenuePrevious.getValue()))
                .operatingIncomeGrowthRate(growthRate(
                        operatingIncome == null ? null : operatingIncome.getValue(),
                        operatingIncomePrevious == null ? null : operatingIncomePrevious.getValue()))
                .netIncomeGrowthRate(growthRate(
                        netIncome == null ? null : netIncome.getValue(),
                        netIncomePrevious == null ? null : netIncomePrevious.getValue()))
                .currency("USD")
                .marketCap(null)
                .per(null)
                .eps(eps)
                .ebitda(null)
                .profitMargin(profitMargin)
                .returnOnEquity(returnOnEquity)
                .dividendPerShare(dividendSnapshot == null ? null : dividendSnapshot.getDividendPerShare())
                .dividendYield(null)
                .dividendGrowthRate(dividendSnapshot == null ? null : dividendSnapshot.getDividendGrowthRate())
                .dividendPayoutRatio(dividendSnapshot == null ? null : dividendSnapshot.getDividendPayoutRatio())
                .build();
    }

    private InvestAssistantV3Dto.DividendSnapshot buildDividendSnapshot(JsonNode companyFacts) {
        List<AnnualFact> facts = annualFacts(companyFacts, "us-gaap", DIVIDEND_PER_SHARE_CONCEPTS);
        if (facts.isEmpty()) {
            return null;
        }

        List<InvestAssistantV3Dto.DividendHistoryPoint> history = new ArrayList<>();
        for (AnnualFact fact : facts.stream().limit(3).toList()) {
            history.add(InvestAssistantV3Dto.DividendHistoryPoint.builder()
                    .businessYear(fact.getBusinessYear())
                    .dividendPerShare(fact.getValue())
                    .reportedDividendYield(null)
                    .build());
        }

        BigDecimal latest = facts.get(0).getValue();
        BigDecimal previous = facts.size() > 1 ? facts.get(1).getValue() : null;
        BigDecimal growth = growthRate(latest, previous);

        BigDecimal payoutRatio = null;
        BigDecimal eps = latestAnnualFactValue(companyFacts, "us-gaap", EPS_CONCEPTS);
        if (latest != null && eps != null && eps.compareTo(BigDecimal.ZERO) > 0) {
            payoutRatio = latest.multiply(BigDecimal.valueOf(100)).divide(eps, 4, RoundingMode.HALF_UP);
        }

        return InvestAssistantV3Dto.DividendSnapshot.builder()
                .dividendPerShare(latest)
                .dividendYield(null)
                .dividendGrowthRate(growth)
                .dividendPayoutRatio(payoutRatio)
                .dividendLabel(resolveDividendLabel(null, growth))
                .history(history)
                .build();
    }

    private Integer resolveBusinessYear(AnnualFact... facts) {
        for (AnnualFact fact : facts) {
            if (fact != null && fact.getBusinessYear() != null) {
                return fact.getBusinessYear();
            }
        }
        return null;
    }

    private AnnualFact latestAnnualFact(JsonNode companyFacts, String taxonomy, List<String> concepts) {
        List<AnnualFact> facts = annualFacts(companyFacts, taxonomy, concepts);
        return facts.isEmpty() ? null : facts.get(0);
    }

    private AnnualFact previousAnnualFact(JsonNode companyFacts, String taxonomy, List<String> concepts) {
        List<AnnualFact> facts = annualFacts(companyFacts, taxonomy, concepts);
        return facts.size() > 1 ? facts.get(1) : null;
    }

    private BigDecimal latestAnnualFactValue(JsonNode companyFacts, String taxonomy, List<String> concepts) {
        AnnualFact fact = latestAnnualFact(companyFacts, taxonomy, concepts);
        return fact == null ? null : fact.getValue();
    }

    private List<AnnualFact> annualFacts(JsonNode companyFacts, String taxonomy, List<String> concepts) {
        List<AnnualFact> results = new ArrayList<>();
        for (String concept : concepts) {
            JsonNode units = companyFacts.path("facts").path(taxonomy).path(concept).path("units");
            if (!units.isObject()) {
                continue;
            }

            units.fields().forEachRemaining(entry -> {
                JsonNode items = entry.getValue();
                if (!items.isArray()) {
                    return;
                }
                for (JsonNode item : items) {
                    String form = text(item, "form", "");
                    String fiscalPeriod = text(item, "fp", "");
                    Integer businessYear = integerValue(item, "fy");
                    BigDecimal value = decimal(item, "val");
                    if (!ANNUAL_FORMS.contains(form) || !"FY".equalsIgnoreCase(fiscalPeriod) || businessYear == null || value == null) {
                        continue;
                    }
                    results.add(AnnualFact.builder()
                            .businessYear(businessYear)
                            .filed(text(item, "filed", null))
                            .value(value)
                            .build());
                }
            });

            if (!results.isEmpty()) {
                break;
            }
        }

        results.sort(Comparator
                .comparing(AnnualFact::getBusinessYear, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(AnnualFact::getFiled, Comparator.nullsLast(Comparator.reverseOrder())));

        List<AnnualFact> deduplicated = new ArrayList<>();
        for (AnnualFact item : results) {
            boolean exists = deduplicated.stream()
                    .anyMatch(existing -> existing.getBusinessYear().equals(item.getBusinessYear()));
            if (!exists) {
                deduplicated.add(item);
            }
        }
        return deduplicated;
    }

    private TickerRecord resolveTickerRecord(String symbol) {
        loadTickersIfNeeded();
        TickerRecord record = tickerCache.get(symbol);
        if (record == null) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "SEC 티커 목록에서 종목을 찾을 수 없습니다. 종목: " + symbol);
        }
        return record;
    }

    private synchronized void loadTickersIfNeeded() {
        if (tickerLoaded) {
            return;
        }

        JsonNode node = getJsonNode(investProperties.getUs().getSec().getTickersUrl());
        node.fields().forEachRemaining(entry -> {
            JsonNode item = entry.getValue();
            String ticker = text(item, "ticker", null);
            String companyName = text(item, "title", null);
            Integer cik = integerValue(item, "cik_str");
            if (StringUtils.hasText(ticker) && cik != null) {
                tickerCache.put(ticker.trim().toUpperCase(Locale.ROOT), TickerRecord.builder()
                        .ticker(ticker.trim().toUpperCase(Locale.ROOT))
                        .companyName(companyName)
                        .cik(cik)
                        .build());
            }
        });
        tickerLoaded = true;
    }

    private JsonNode getJsonNode(String url) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setAccept(List.of(MediaType.APPLICATION_JSON));
            headers.set(HttpHeaders.USER_AGENT, investProperties.getUs().getSec().getUserAgent());
            String body = ExternalApiResponseReader.getForUtf8(restTemplate, url, headers, SEC_JSON_MAX_BYTES);
            if (!StringUtils.hasText(body)) {
                throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                        "SEC EDGAR 응답이 비어 있습니다.");
            }
            return objectMapper.readTree(body);
        } catch (BusinessLogicException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("SEC EDGAR request failed. endpoint={}, errorType={}", secEndpointLabel(url), ex.getClass().getSimpleName());
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "SEC EDGAR 요청에 실패했습니다.");
        }
    }

    private String secEndpointLabel(String url) {
        if (url == null) {
            return "unknown";
        }
        if (url.contains("/submissions/")) {
            return "submissions";
        }
        if (url.contains("/api/xbrl/companyfacts/")) {
            return "companyfacts";
        }
        if (url.equals(investProperties.getUs().getSec().getTickersUrl())) {
            return "tickers";
        }
        return "sec";
    }

    private String normalizeSymbol(String rawSymbol) {
        if (!StringUtils.hasText(rawSymbol)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "종목코드를 입력해주세요.");
        }
        return rawSymbol.trim().toUpperCase(Locale.ROOT);
    }

    private String text(JsonNode node, String fieldName, String defaultValue) {
        JsonNode value = node.path(fieldName);
        if (value.isMissingNode() || value.isNull()) {
            return defaultValue;
        }
        String raw = value.asText();
        return StringUtils.hasText(raw) ? raw.trim() : defaultValue;
    }

    private BigDecimal decimal(JsonNode node, String fieldName) {
        String raw = text(node, fieldName, null);
        if (!StringUtils.hasText(raw) || "None".equalsIgnoreCase(raw) || "-".equals(raw)) {
            return null;
        }
        try {
            return new BigDecimal(raw.replace(",", "")).setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Integer parseNumber(String raw) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        String digits = raw.replaceAll("[^0-9]", "");
        if (!StringUtils.hasText(digits)) {
            return null;
        }
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private Integer integerValue(JsonNode node, String fieldName) {
        JsonNode value = node.path(fieldName);
        if (value.isInt() || value.isLong()) {
            return value.asInt();
        }
        return parseNumber(text(node, fieldName, null));
    }

    private String padCik(Integer cik) {
        return String.format("%010d", cik);
    }

    private BigDecimal percentRatio(BigDecimal numerator, BigDecimal denominator) {
        if (numerator == null || denominator == null || denominator.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        return numerator.multiply(BigDecimal.valueOf(100))
                .divide(denominator.abs(), 4, RoundingMode.HALF_UP);
    }

    private BigDecimal growthRate(BigDecimal current, BigDecimal previous) {
        if (current == null || previous == null || previous.compareTo(BigDecimal.ZERO) == 0) {
            return null;
        }
        return current.subtract(previous)
                .multiply(BigDecimal.valueOf(100))
                .divide(previous.abs(), 4, RoundingMode.HALF_UP);
    }

    private BigDecimal computeDividendYield(
            BigDecimal dividendPerShare,
            InvestAssistantDto.PriceSnapshot priceSnapshot,
            BigDecimal fallback) {
        if (dividendPerShare != null
                && priceSnapshot != null
                && priceSnapshot.getPrice() != null
                && priceSnapshot.getPrice().compareTo(BigDecimal.ZERO) > 0) {
            return dividendPerShare.multiply(BigDecimal.valueOf(100))
                    .divide(priceSnapshot.getPrice(), 4, RoundingMode.HALF_UP);
        }
        return fallback;
    }

    private String resolveDividendLabel(BigDecimal dividendYield, BigDecimal dividendGrowthRate) {
        if (dividendYield == null && dividendGrowthRate == null) {
            return "정보 부족";
        }
        if (dividendYield != null && dividendYield.compareTo(BigDecimal.valueOf(3)) >= 0
                && dividendGrowthRate != null && dividendGrowthRate.compareTo(BigDecimal.ZERO) > 0) {
            return "배당 매력 높음";
        }
        if (dividendYield != null && dividendYield.compareTo(BigDecimal.valueOf(1.5)) >= 0) {
            return "배당 안정 구간";
        }
        if (dividendGrowthRate != null && dividendGrowthRate.compareTo(BigDecimal.ZERO) > 0) {
            return "배당 성장 확인";
        }
        return "배당 보통";
    }

    @Getter
    @Builder
    public static class UsProfilePayload {
        private String symbol;
        private String companyName;
        private InvestAssistantV2Dto.AssetOverview overview;
        private InvestAssistantDto.FinancialSummary financialSummary;
        private InvestAssistantV3Dto.DividendSnapshot dividendSnapshot;
        private BigDecimal sharesOutstanding;
    }

    @Getter
    @Builder
    private static class TickerRecord {
        private String ticker;
        private String companyName;
        private Integer cik;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    private static class AnnualFact {
        private Integer businessYear;
        private String filed;
        private BigDecimal value;
    }

    @AllArgsConstructor
    private static class CachedProfile {
        private UsProfilePayload payload;
        private long expiresAtMillis;
    }
}
