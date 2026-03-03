package community.invest.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.config.InvestProperties;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import community.invest.dto.InvestChartDto;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlphaVantageInvestService {

    private static final DateTimeFormatter NEWS_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss", Locale.US);

    private final InvestProperties investProperties;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = new RestTemplate();

    public UsAnalysisPayload getAnalysis(String rawSymbol) {
        UsProfilePayload profile = getCompanyProfile(rawSymbol);
        InvestAssistantDto.PriceSnapshot priceSnapshot = getPriceSnapshot(rawSymbol);

        return UsAnalysisPayload.builder()
                .symbol(profile.getSymbol())
                .companyName(profile.getCompanyName())
                .overview(profile.getOverview())
                .priceSnapshot(priceSnapshot)
                .financialSummary(profile.getFinancialSummary())
                .technicalIndicators(getTechnicalIndicators(profile.getSymbol()))
                .newsIssues(getNewsIssues(profile.getSymbol()))
                .build();
    }

    public UsProfilePayload getCompanyProfile(String rawSymbol) {
        String symbol = normalizeSymbol(rawSymbol);
        validateApiKey();

        JsonNode overview = getResponseNode(symbol, "OVERVIEW");
        if (!overview.isObject() || overview.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "Alpha Vantage returned empty overview data for symbol: " + symbol);
        }

        return UsProfilePayload.builder()
                .symbol(symbol)
                .companyName(text(overview, "Name", symbol))
                .overview(buildAssetOverview(overview))
                .financialSummary(buildFinancialSummary(overview))
                .build();
    }

    public InvestAssistantDto.PriceSnapshot getPriceSnapshot(String rawSymbol) {
        String symbol = normalizeSymbol(rawSymbol);
        validateApiKey();

        JsonNode quoteNode = getResponseNode(symbol, "GLOBAL_QUOTE");
        JsonNode quote = quoteNode.path("Global Quote");
        if (!quote.isObject() || quote.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "Alpha Vantage returned empty quote data for symbol: " + symbol);
        }
        return buildPriceSnapshot(quote);
    }

    public List<InvestAssistantV2Dto.NewsIssue> getNewsIssues(String rawSymbol) {
        String symbol = normalizeSymbol(rawSymbol);
        validateApiKey();

        JsonNode node = getResponseNode(symbol, "NEWS_SENTIMENT");
        JsonNode feed = node.path("feed");
        if (!feed.isArray()) {
            return List.of();
        }

        List<InvestAssistantV2Dto.NewsIssue> issues = new ArrayList<>();
        for (JsonNode item : feed) {
            List<String> relatedSymbols = new ArrayList<>();
            JsonNode tickerSentiment = item.path("ticker_sentiment");
            if (tickerSentiment.isArray()) {
                for (JsonNode ticker : tickerSentiment) {
                    String tickerSymbol = text(ticker, "ticker", null);
                    if (StringUtils.hasText(tickerSymbol)) {
                        relatedSymbols.add(tickerSymbol);
                    }
                }
            }

            issues.add(InvestAssistantV2Dto.NewsIssue.builder()
                    .title(text(item, "title", null))
                    .source(text(item, "source", null))
                    .publishedAt(formatNewsTime(text(item, "time_published", null)))
                    .summary(text(item, "summary", null))
                    .url(text(item, "url", null))
                    .sentimentScore(decimal(item, "overall_sentiment_score"))
                    .sentimentLabel(text(item, "overall_sentiment_label", null))
                    .relatedSymbols(relatedSymbols)
                    .build());
        }

        issues.sort(Comparator.comparing(InvestAssistantV2Dto.NewsIssue::getPublishedAt,
                Comparator.nullsLast(Comparator.reverseOrder())));
        return issues.size() > 5 ? new ArrayList<>(issues.subList(0, 5)) : issues;
    }

    public InvestAssistantV2Dto.TechnicalIndicators getTechnicalIndicators(String rawSymbol) {
        String symbol = normalizeSymbol(rawSymbol);
        validateApiKey();

        JsonNode node = getResponseNode(symbol, "TIME_SERIES_DAILY_ADJUSTED");
        JsonNode series = node.path("Time Series (Daily)");
        if (!series.isObject()) {
            return InvestAssistantV2Dto.TechnicalIndicators.builder().build();
        }

        List<String> dates = new ArrayList<>();
        series.fieldNames().forEachRemaining(dates::add);
        dates.sort(Comparator.reverseOrder());

        List<BigDecimal> closes = new ArrayList<>();
        for (String date : dates) {
            BigDecimal close = decimal(series.path(date), "4. close");
            if (close != null) {
                closes.add(close);
            }
        }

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

    public InvestChartService.ChartSeries getDailyChartSeries(String rawSymbol) {
        String symbol = normalizeSymbol(rawSymbol);
        validateApiKey();

        JsonNode node = getResponseNode(symbol, "TIME_SERIES_DAILY_ADJUSTED");
        JsonNode series = node.path("Time Series (Daily)");
        if (!series.isObject()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "Alpha Vantage returned empty daily history for symbol: " + symbol);
        }

        List<String> dates = new ArrayList<>();
        series.fieldNames().forEachRemaining(dates::add);
        dates.sort(Comparator.naturalOrder());

        List<InvestChartDto.CandlePoint> points = new ArrayList<>();
        for (String date : dates) {
            JsonNode candle = series.path(date);
            points.add(InvestChartDto.CandlePoint.builder()
                    .tradingDate(date)
                    .open(decimal(candle, "1. open"))
                    .high(decimal(candle, "2. high"))
                    .low(decimal(candle, "3. low"))
                    .close(decimal(candle, "4. close"))
                    .volume(decimal(candle, "6. volume"))
                    .build());
        }

        return InvestChartService.ChartSeries.builder()
                .source("ALPHA_VANTAGE")
                .currency("USD")
                .points(points)
                .limitations(List.of("US chart uses Alpha Vantage daily history and server-side weekly/monthly aggregation."))
                .build();
    }

    public InvestAssistantV2Dto.ComparisonItem getComparisonItem(String rawSymbol) {
        UsAnalysisPayload payload = getAnalysis(rawSymbol);
        InvestAssistantDto.FinancialSummary summary = payload.getFinancialSummary();

        return InvestAssistantV2Dto.ComparisonItem.builder()
                .symbol(payload.getSymbol())
                .companyName(payload.getCompanyName())
                .sector(payload.getOverview() == null ? null : payload.getOverview().getSector())
                .price(payload.getPriceSnapshot() == null ? null : payload.getPriceSnapshot().getPrice())
                .changePercent(payload.getPriceSnapshot() == null ? null : payload.getPriceSnapshot().getChangePercent())
                .marketCap(summary == null ? null : summary.getMarketCap())
                .per(summary == null ? null : summary.getPer())
                .revenueGrowthRate(summary == null ? null : summary.getRevenueGrowthRate())
                .opinionTag(buildOpinionTag(summary))
                .build();
    }

    private String buildOpinionTag(InvestAssistantDto.FinancialSummary summary) {
        int score = 0;
        if (summary != null) {
            if (positive(summary.getProfitMargin())) {
                score += 1;
            }
            if (positive(summary.getReturnOnEquity())) {
                score += 1;
            }
            if (positive(summary.getRevenueGrowthRate())) {
                score += 1;
            }
        }
        return score >= 3 ? "POSITIVE" : (score == 2 ? "NEUTRAL" : "CAUTION");
    }

    private boolean positive(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0;
    }

    private InvestAssistantV2Dto.AssetOverview buildAssetOverview(JsonNode overview) {
        return InvestAssistantV2Dto.AssetOverview.builder()
                .source("ALPHA_VANTAGE")
                .exchange(text(overview, "Exchange", null))
                .currency(text(overview, "Currency", null))
                .sector(text(overview, "Sector", null))
                .industry(text(overview, "Industry", null))
                .description(text(overview, "Description", null))
                .build();
    }

    private InvestAssistantDto.PriceSnapshot buildPriceSnapshot(JsonNode quote) {
        return InvestAssistantDto.PriceSnapshot.builder()
                .source("ALPHA_VANTAGE")
                .asOfDate(text(quote, "07. latest trading day", LocalDate.now().toString()))
                .price(decimal(quote, "05. price"))
                .changeAmount(decimal(quote, "09. change"))
                .changePercent(percent(quote, "10. change percent"))
                .open(decimal(quote, "02. open"))
                .high(decimal(quote, "03. high"))
                .low(decimal(quote, "04. low"))
                .previousClose(decimal(quote, "08. previous close"))
                .volume(decimal(quote, "06. volume"))
                .build();
    }

    private InvestAssistantDto.FinancialSummary buildFinancialSummary(JsonNode overview) {
        return InvestAssistantDto.FinancialSummary.builder()
                .source("ALPHA_VANTAGE")
                .businessYear(null)
                .reportCode(null)
                .revenue(decimal(overview, "RevenueTTM"))
                .operatingIncome(null)
                .netIncome(null)
                .totalAssets(null)
                .totalLiabilities(null)
                .totalEquity(null)
                .currentAssets(null)
                .currentLiabilities(null)
                .debtRatio(normalizeRatio(decimal(overview, "DebtToEquity")))
                .currentRatio(null)
                .revenueGrowthRate(normalizePercent(decimal(overview, "QuarterlyRevenueGrowthYOY")))
                .currency(text(overview, "Currency", null))
                .marketCap(decimal(overview, "MarketCapitalization"))
                .per(decimal(overview, "PERatio"))
                .eps(decimal(overview, "EPS"))
                .ebitda(decimal(overview, "EBITDA"))
                .profitMargin(normalizePercent(decimal(overview, "ProfitMargin")))
                .returnOnEquity(normalizePercent(decimal(overview, "ReturnOnEquityTTM")))
                .dividendYield(normalizePercent(decimal(overview, "DividendYield")))
                .build();
    }

    private JsonNode getResponseNode(String symbol, String function) {
        String uri = UriComponentsBuilder.fromHttpUrl(investProperties.getUs().getAlphaVantage().getBaseUrl())
                .queryParam("function", function)
                .queryParam("symbol", symbol)
                .queryParam("apikey", investProperties.getUs().getAlphaVantage().getApiKey())
                .build()
                .toUriString();

        String body = restTemplate.getForObject(uri, String.class);
        if (!StringUtils.hasText(body)) {
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "Alpha Vantage returned empty response for function: " + function);
        }

        try {
            JsonNode node = objectMapper.readTree(body);
            String note = text(node, "Note", null);
            String info = text(node, "Information", null);
            String error = text(node, "Error Message", null);
            if (StringUtils.hasText(note) || StringUtils.hasText(info) || StringUtils.hasText(error)) {
                String message = StringUtils.hasText(error) ? error : (StringUtils.hasText(note) ? note : info);
                log.warn("Alpha Vantage response warning. function={}, symbol={}, message={}", function, symbol, message);
                throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                        "Alpha Vantage API error: " + message);
            }
            return node;
        } catch (BusinessLogicException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "Failed to parse Alpha Vantage response for function: " + function);
        }
    }

    private void validateApiKey() {
        if (!StringUtils.hasText(investProperties.getUs().getAlphaVantage().getApiKey())) {
            throw new BusinessLogicException(ExceptionCode.INVEST_PROVIDER_NOT_CONFIGURED,
                    "invest.us.alpha-vantage.api-key is required");
        }
    }

    private String normalizeSymbol(String rawSymbol) {
        if (!StringUtils.hasText(rawSymbol)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "symbol is required");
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

        String normalized = raw.replace("%", "").replace(",", "").trim();
        try {
            return new BigDecimal(normalized).setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private BigDecimal percent(JsonNode node, String fieldName) {
        return normalizePercent(decimal(node, fieldName));
    }

    private BigDecimal normalizePercent(BigDecimal value) {
        if (value == null) {
            return null;
        }
        if (value.abs().compareTo(BigDecimal.ONE) <= 0) {
            return value.multiply(BigDecimal.valueOf(100)).setScale(4, RoundingMode.HALF_UP);
        }
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    private BigDecimal normalizeRatio(BigDecimal value) {
        if (value == null) {
            return null;
        }
        if (value.abs().compareTo(BigDecimal.valueOf(10)) <= 0) {
            return value.multiply(BigDecimal.valueOf(100)).setScale(4, RoundingMode.HALF_UP);
        }
        return value.setScale(4, RoundingMode.HALF_UP);
    }

    private String formatNewsTime(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDateTime.parse(value, NEWS_TIME_FORMAT).toString();
        } catch (Exception ex) {
            return value;
        }
    }

    @Getter
    @Builder
    public static class UsAnalysisPayload {
        private String symbol;
        private String companyName;
        private InvestAssistantV2Dto.AssetOverview overview;
        private InvestAssistantDto.PriceSnapshot priceSnapshot;
        private InvestAssistantDto.FinancialSummary financialSummary;
        private InvestAssistantV2Dto.TechnicalIndicators technicalIndicators;
        private List<InvestAssistantV2Dto.NewsIssue> newsIssues;
    }

    @Getter
    @Builder
    public static class UsProfilePayload {
        private String symbol;
        private String companyName;
        private InvestAssistantV2Dto.AssetOverview overview;
        private InvestAssistantDto.FinancialSummary financialSummary;
    }
}
