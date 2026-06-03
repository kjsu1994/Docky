package community.invest.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.common.http.ExternalApiResponseReader;
import community.common.http.ExternalApiRestTemplateFactory;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.config.InvestProperties;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestChartDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class KisInvestPriceService {

    private static final String TOKEN_PATH = "/oauth2/tokenP";
    private static final String DOMESTIC_QUOTE_PATH = "/uapi/domestic-stock/v1/quotations/inquire-price";
    private static final String DOMESTIC_DAILY_CHART_PATH = "/uapi/domestic-stock/v1/quotations/inquire-daily-itemchartprice";
    private static final String OVERSEAS_QUOTE_PATH = "/uapi/overseas-price/v1/quotations/price";
    private static final String OVERSEAS_DAILY_CHART_PATH = "/uapi/overseas-price/v1/quotations/dailyprice";
    private static final String DOMESTIC_TR_ID = "FHKST01010100";
    private static final String DOMESTIC_DAILY_CHART_TR_ID = "FHKST03010100";
    private static final String OVERSEAS_TR_ID = "HHDFS00000300";
    private static final String OVERSEAS_DAILY_CHART_TR_ID = "HHDFS76240000";
    private static final List<String> US_EXCHANGE_CODES = List.of("NAS", "NYS", "AMS");
    private static final int CONNECT_TIMEOUT_MS = 2_000;
    private static final int READ_TIMEOUT_MS = 8_000;
    private static final int KIS_JSON_MAX_BYTES = 2 * 1024 * 1024;
    private static final int KIS_TOKEN_MAX_BYTES = 64 * 1024;

    private final InvestProperties investProperties;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = ExternalApiRestTemplateFactory.create(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS);

    private volatile String accessToken;
    private volatile Instant accessTokenExpiresAt;

    public boolean isConfigured() {
        InvestProperties.Kis kis = investProperties.getKis();
        return kis.isEnabled()
                && StringUtils.hasText(kis.getAppKey())
                && StringUtils.hasText(kis.getAppSecret());
    }

    public InvestAssistantDto.PriceSnapshot getPriceSnapshot(InvestMarket market, String symbol) {
        if (!isConfigured()) {
            return null;
        }

        try {
            if (market == InvestMarket.KR) {
                return getDomesticPriceSnapshot(symbol);
            }
            return getOverseasPriceSnapshot(symbol);
        } catch (BusinessLogicException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("KIS price lookup failed. market={}, symbol={}", market, symbol, ex);
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "KIS 현재가 조회에 실패했습니다. 종목: " + symbol);
        }
    }

    public List<InvestChartDto.CandlePoint> getDomesticDailyCandles(String symbol) {
        return getDomesticDailyCandles(symbol, LocalDate.now().minusMonths(18));
    }

    public List<InvestChartDto.CandlePoint> getDomesticDailyCandles(String symbol, LocalDate startDate) {
        return getDomesticCandles(symbol, "DAY", startDate);
    }

    public List<InvestChartDto.CandlePoint> getDomesticCandles(String symbol, String interval, LocalDate startDate) {
        if (!isConfigured()) {
            return List.of();
        }

        String endDate = LocalDate.now().toString().replace("-", "");
        String normalizedStartDate = (startDate == null ? LocalDate.now().minusMonths(18) : startDate)
                .toString()
                .replace("-", "");
        String uri = UriComponentsBuilder.fromHttpUrl(resolveBaseUrl() + DOMESTIC_DAILY_CHART_PATH)
                .queryParam("FID_COND_MRKT_DIV_CODE", "J")
                .queryParam("FID_INPUT_ISCD", normalizeSymbol(symbol))
                .queryParam("FID_INPUT_DATE_1", normalizedStartDate)
                .queryParam("FID_INPUT_DATE_2", endDate)
                .queryParam("FID_PERIOD_DIV_CODE", resolveDomesticPeriodCode(interval))
                .queryParam("FID_ORG_ADJ_PRC", "0")
                .build()
                .toUriString();

        JsonNode root = exchangeForNode(uri, DOMESTIC_DAILY_CHART_TR_ID);
        JsonNode output = root.path("output2");

        List<InvestChartDto.CandlePoint> points = new java.util.ArrayList<>();
        if (output.isArray()) {
            for (JsonNode candle : output) {
                addChartPoint(points, candle);
            }
        }
        if (points.isEmpty()) {
            addChartPoint(points, root.path("output1"));
        }
        if (points.isEmpty()) {
            InvestAssistantDto.PriceSnapshot snapshot = getDomesticPriceSnapshot(symbol);
            if (snapshot != null && StringUtils.hasText(snapshot.getAsOfDate())) {
                points.add(InvestChartDto.CandlePoint.builder()
                        .tradingDate(formatDate(snapshot.getAsOfDate()))
                        .open(snapshot.getOpen())
                        .high(snapshot.getHigh())
                        .low(snapshot.getLow())
                        .close(snapshot.getPrice())
                        .volume(snapshot.getVolume())
                        .build());
            }
        }

        points.sort(java.util.Comparator.comparing(InvestChartDto.CandlePoint::getTradingDate));
        return points;
    }

    public List<InvestChartDto.CandlePoint> getOverseasDailyCandles(String symbol) {
        return getOverseasDailyCandles(symbol, LocalDate.now().minusMonths(18));
    }

    public List<InvestChartDto.CandlePoint> getOverseasDailyCandles(String symbol, LocalDate startDate) {
        return getOverseasCandles(symbol, "DAY", startDate);
    }

    public List<InvestChartDto.CandlePoint> getOverseasCandles(String symbol, String interval, LocalDate startDate) {
        if (!isConfigured()) {
            return List.of();
        }

        if (!"DAY".equalsIgnoreCase(interval)) {
            List<InvestChartDto.CandlePoint> directPoints = getOverseasDirectPeriodCandles(symbol, interval);
            if (!directPoints.isEmpty()) {
                return directPoints;
            }
        }

        String normalizedSymbol = normalizeSymbol(symbol);
        LocalDate normalizedStartDate = startDate == null ? LocalDate.now().minusMonths(18) : startDate;

        for (String exchangeCode : US_EXCHANGE_CODES) {
            LocalDate endDate = LocalDate.now();
            Map<String, InvestChartDto.CandlePoint> collected = new LinkedHashMap<>();

            for (int page = 0; page < 12 && !endDate.isBefore(normalizedStartDate); page += 1) {
                String uri = UriComponentsBuilder.fromHttpUrl(resolveBaseUrl() + OVERSEAS_DAILY_CHART_PATH)
                        .queryParam("AUTH", "")
                        .queryParam("EXCD", exchangeCode)
                        .queryParam("SYMB", normalizedSymbol)
                        .queryParam("GUBN", "0")
                        .queryParam("BYMD", endDate.toString().replace("-", ""))
                        .queryParam("MODP", "1")
                        .build()
                        .toUriString();

                JsonNode root = exchangeForNode(uri, OVERSEAS_DAILY_CHART_TR_ID);
                JsonNode output = root.path("output2");

                List<InvestChartDto.CandlePoint> pagePoints = new ArrayList<>();
                if (output.isArray()) {
                    for (JsonNode candle : output) {
                        addOverseasChartPoint(pagePoints, candle);
                    }
                }
                if (pagePoints.isEmpty()) {
                    break;
                }

                for (InvestChartDto.CandlePoint point : pagePoints) {
                    if (point.getTradingDate() == null) {
                        continue;
                    }
                    LocalDate tradingDate = LocalDate.parse(point.getTradingDate());
                    if (!tradingDate.isBefore(normalizedStartDate)) {
                        collected.putIfAbsent(point.getTradingDate(), point);
                    }
                }

                LocalDate oldestDate = pagePoints.stream()
                        .map(InvestChartDto.CandlePoint::getTradingDate)
                        .filter(StringUtils::hasText)
                        .map(LocalDate::parse)
                        .min(LocalDate::compareTo)
                        .orElse(null);

                if (oldestDate == null || !oldestDate.isBefore(endDate)) {
                    break;
                }
                endDate = oldestDate.minusDays(1);
            }

            List<InvestChartDto.CandlePoint> points = new ArrayList<>(collected.values());
            if (!points.isEmpty()) {
                points.sort(Comparator.comparing(InvestChartDto.CandlePoint::getTradingDate));
                return points;
            }
        }

        return List.of();
    }

    private List<InvestChartDto.CandlePoint> getOverseasDirectPeriodCandles(String symbol, String interval) {
        String normalizedSymbol = normalizeSymbol(symbol);
        String normalizedInterval = interval == null ? "DAY" : interval.trim().toUpperCase(Locale.ROOT);
        String gubn = resolveOverseasPeriodCode(normalizedInterval);
        String endDate = LocalDate.now().toString().replace("-", "");

        for (String exchangeCode : US_EXCHANGE_CODES) {
            String uri = UriComponentsBuilder.fromHttpUrl(resolveBaseUrl() + OVERSEAS_DAILY_CHART_PATH)
                    .queryParam("AUTH", "")
                    .queryParam("EXCD", exchangeCode)
                    .queryParam("SYMB", normalizedSymbol)
                    .queryParam("GUBN", gubn)
                    .queryParam("BYMD", endDate)
                    .queryParam("MODP", "1")
                    .build()
                    .toUriString();

            JsonNode root = exchangeForNode(uri, OVERSEAS_DAILY_CHART_TR_ID);
            JsonNode output = root.path("output2");

            List<InvestChartDto.CandlePoint> points = new ArrayList<>();
            if (output.isArray()) {
                for (JsonNode candle : output) {
                    addOverseasChartPoint(points, candle);
                }
            }
            if (!points.isEmpty()) {
                points.sort(Comparator.comparing(InvestChartDto.CandlePoint::getTradingDate));
                return points;
            }
        }
        return List.of();
    }

    private void addChartPoint(List<InvestChartDto.CandlePoint> points, JsonNode candle) {
        if (candle == null || candle.isMissingNode() || candle.isNull()) {
            return;
        }
        String tradingDate = firstText(candle, "stck_bsop_date", "xymd", "date", null);
        BigDecimal close = firstDecimal(candle, "stck_clpr", "stck_prpr", "close", "last");
        if (!StringUtils.hasText(tradingDate) || close == null) {
            return;
        }

        points.add(InvestChartDto.CandlePoint.builder()
                .tradingDate(formatDate(tradingDate))
                .open(firstDecimal(candle, "stck_oprc", "open"))
                .high(firstDecimal(candle, "stck_hgpr", "high"))
                .low(firstDecimal(candle, "stck_lwpr", "low"))
                .close(close)
                .volume(firstDecimal(candle, "acml_vol", "volume"))
                .build());
    }

    private void addOverseasChartPoint(List<InvestChartDto.CandlePoint> points, JsonNode candle) {
        if (candle == null || candle.isMissingNode() || candle.isNull()) {
            return;
        }
        String tradingDate = firstText(candle, "xymd", "date", null);
        BigDecimal close = firstDecimal(candle, "clos", "last", "close");
        if (!StringUtils.hasText(tradingDate) || close == null) {
            return;
        }

        points.add(InvestChartDto.CandlePoint.builder()
                .tradingDate(formatDate(tradingDate))
                .open(firstDecimal(candle, "open", "t_open"))
                .high(firstDecimal(candle, "high", "t_high"))
                .low(firstDecimal(candle, "low", "t_low"))
                .close(close)
                .volume(firstDecimal(candle, "tvol", "pvol", "volume"))
                .build());
    }

    private InvestAssistantDto.PriceSnapshot getDomesticPriceSnapshot(String symbol) {
        String uri = UriComponentsBuilder.fromHttpUrl(resolveBaseUrl() + DOMESTIC_QUOTE_PATH)
                .queryParam("FID_COND_MRKT_DIV_CODE", "J")
                .queryParam("FID_INPUT_ISCD", normalizeSymbol(symbol))
                .build()
                .toUriString();

        JsonNode output = exchangeForNode(uri, DOMESTIC_TR_ID).path("output");
        if (!output.isObject() || output.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "KIS 국내 현재가 데이터가 비어 있습니다. 종목: " + symbol);
        }

        return InvestAssistantDto.PriceSnapshot.builder()
                .source("KIS")
                .asOfDate(text(output, "stck_bsop_date", null))
                .price(decimal(output, "stck_prpr"))
                .changeAmount(decimal(output, "prdy_vrss"))
                .changePercent(decimal(output, "prdy_ctrt"))
                .open(decimal(output, "stck_oprc"))
                .high(decimal(output, "stck_hgpr"))
                .low(decimal(output, "stck_lwpr"))
                .previousClose(decimal(output, "stck_sdpr"))
                .volume(decimal(output, "acml_vol"))
                .build();
    }

    private InvestAssistantDto.PriceSnapshot getOverseasPriceSnapshot(String symbol) {
        String normalizedSymbol = normalizeSymbol(symbol);
        for (String exchangeCode : US_EXCHANGE_CODES) {
            String uri = UriComponentsBuilder.fromHttpUrl(resolveBaseUrl() + OVERSEAS_QUOTE_PATH)
                    .queryParam("AUTH", "")
                    .queryParam("EXCD", exchangeCode)
                    .queryParam("SYMB", normalizedSymbol)
                    .build()
                    .toUriString();

            JsonNode output = exchangeForNode(uri, OVERSEAS_TR_ID).path("output");
            if (!output.isObject() || output.isEmpty()) {
                continue;
            }

            BigDecimal last = firstDecimal(output, "last", "stck_prpr");
            if (last == null) {
                continue;
            }

            return InvestAssistantDto.PriceSnapshot.builder()
                    .source("KIS")
                    .asOfDate(firstText(output, "xymd", "trd_dt", "date", null))
                    .price(last)
                    .changeAmount(firstDecimal(output, "t_xdif", "diff", "prdy_vrss"))
                    .changePercent(firstDecimal(output, "t_xrat", "rate", "prdy_ctrt"))
                    .open(firstDecimal(output, "open", "t_open"))
                    .high(firstDecimal(output, "high", "t_high"))
                    .low(firstDecimal(output, "low", "t_low"))
                    .previousClose(firstDecimal(output, "clos", "base", "stck_sdpr"))
                    .volume(firstDecimal(output, "tvol", "pvol", "acml_vol"))
                    .build();
        }

        throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                "KIS 해외 현재가 데이터가 비어 있습니다. 종목: " + symbol);
    }

    private JsonNode exchangeForNode(String uri, String trId) {
        String body = ExternalApiResponseReader.getForUtf8(
                restTemplate,
                uri,
                buildHeaders(trId),
                KIS_JSON_MAX_BYTES
        );

        if (!StringUtils.hasText(body)) {
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR, "KIS 응답이 비어 있습니다.");
        }

        try {
            JsonNode root = objectMapper.readTree(body);
            String rtCd = text(root, "rt_cd", null);
            if (StringUtils.hasText(rtCd) && !"0".equals(rtCd)) {
                String message = firstText(root, "msg1", "msg_cd", "msg", "상세 메시지 없음");
                log.warn("KIS API response error. trId={}, rtCd={}, providerMessageLength={}",
                        trId, rtCd, message == null ? 0 : message.length());
                throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                        "KIS API 오류가 발생했습니다. 잠시 후 다시 시도해주세요.");
            }
            return root;
        } catch (BusinessLogicException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "KIS 응답을 해석하지 못했습니다.");
        }
    }

    private HttpHeaders buildHeaders(String trId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(getAccessToken());
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("appkey", investProperties.getKis().getAppKey());
        headers.set("appsecret", investProperties.getKis().getAppSecret());
        headers.set("tr_id", trId);
        headers.set("custtype", "P");
        return headers;
    }

    private String getAccessToken() {
        if (StringUtils.hasText(accessToken) && accessTokenExpiresAt != null
                && Instant.now().isBefore(accessTokenExpiresAt.minusSeconds(60))) {
            return accessToken;
        }
        synchronized (this) {
            if (StringUtils.hasText(accessToken) && accessTokenExpiresAt != null
                    && Instant.now().isBefore(accessTokenExpiresAt.minusSeconds(60))) {
                return accessToken;
            }

            String uri = resolveBaseUrl() + TOKEN_PATH;
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            String body = String.format(
                    Locale.ROOT,
                    "{\"grant_type\":\"client_credentials\",\"appkey\":\"%s\",\"appsecret\":\"%s\"}",
                    investProperties.getKis().getAppKey(),
                    investProperties.getKis().getAppSecret()
            );

            String responseBody = ExternalApiResponseReader.postJsonForUtf8(
                    restTemplate,
                    uri,
                    headers,
                    body,
                    KIS_TOKEN_MAX_BYTES
            );

            try {
                JsonNode root = objectMapper.readTree(responseBody);
                String token = text(root, "access_token", null);
                BigDecimal expiresIn = decimal(root, "expires_in");
                if (!StringUtils.hasText(token)) {
                    throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR, "KIS 토큰 응답이 올바르지 않습니다.");
                }
                accessToken = token;
                long seconds = expiresIn == null ? 3600L : expiresIn.longValue();
                accessTokenExpiresAt = Instant.now().plusSeconds(seconds);
                return accessToken;
            } catch (BusinessLogicException ex) {
                throw ex;
            } catch (Exception ex) {
                throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                        "KIS 토큰 응답을 해석하지 못했습니다.");
            }
        }
    }

    private String resolveBaseUrl() {
        InvestProperties.Kis kis = investProperties.getKis();
        return kis.isMock() ? kis.getMockBaseUrl() : kis.getBaseUrl();
    }

    private String normalizeSymbol(String symbol) {
        return symbol == null ? "" : symbol.trim().toUpperCase(Locale.ROOT);
    }

    private String resolveDomesticPeriodCode(String interval) {
        String normalized = interval == null ? "DAY" : interval.trim().toUpperCase(Locale.ROOT);
        if ("WEEK".equals(normalized)) {
            return "W";
        }
        if ("MONTH".equals(normalized)) {
            return "M";
        }
        return "D";
    }

    private String resolveOverseasPeriodCode(String interval) {
        String normalized = interval == null ? "DAY" : interval.trim().toUpperCase(Locale.ROOT);
        if ("WEEK".equals(normalized)) {
            return "1";
        }
        if ("MONTH".equals(normalized)) {
            return "2";
        }
        return "0";
    }

    private String formatDate(String yyyymmdd) {
        if (yyyymmdd == null || yyyymmdd.length() != 8) {
            return yyyymmdd;
        }
        return yyyymmdd.substring(0, 4) + "-" + yyyymmdd.substring(4, 6) + "-" + yyyymmdd.substring(6, 8);
    }

    private String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            if (field == null) {
                continue;
            }
            String value = text(node, field, null);
            if (StringUtils.hasText(value)) {
                return value;
            }
        }
        return null;
    }

    private BigDecimal firstDecimal(JsonNode node, String... fields) {
        for (String field : fields) {
            BigDecimal value = decimal(node, field);
            if (value != null) {
                return value;
            }
        }
        return null;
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
        if (!StringUtils.hasText(raw) || "-".equals(raw)) {
            return null;
        }
        try {
            return new BigDecimal(raw.replace(",", "").trim()).setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
