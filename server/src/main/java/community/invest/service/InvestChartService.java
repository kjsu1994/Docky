package community.invest.service;

import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestChartDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class InvestChartService {

    private static final int DEFAULT_DAY_VISIBLE_POINTS = 60;
    private static final int DEFAULT_AGGREGATED_VISIBLE_POINTS = 52;
    private static final int INDICATOR_LOOKBACK_POINTS = 35;
    private static final int DEFAULT_DAY_POINTS = DEFAULT_DAY_VISIBLE_POINTS + INDICATOR_LOOKBACK_POINTS;
    private static final int DEFAULT_AGGREGATED_POINTS = DEFAULT_AGGREGATED_VISIBLE_POINTS + INDICATOR_LOOKBACK_POINTS;
    private static final int WEEK_HISTORY_YEARS = 3;
    private static final int MONTH_HISTORY_YEARS = 10;

    private final KisInvestPriceService kisInvestPriceService;

    public InvestChartDto.ChartResponse getChart(String marketValue, String symbol, String intervalValue) {
        InvestMarket market = InvestMarket.from(marketValue);
        ChartInterval interval = ChartInterval.from(intervalValue);

        ChartSeries series = market == InvestMarket.US
                ? getUsDailyChartSeries(symbol, interval)
                : getKrDailyChartSeries(symbol, interval);

        List<InvestChartDto.CandlePoint> points = aggregate(series.getPoints(), interval);
        if (points.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "Chart data is empty for symbol: " + symbol);
        }

        return InvestChartDto.ChartResponse.builder()
                .market(market.name())
                .symbol(symbol == null ? null : symbol.trim().toUpperCase(Locale.ROOT))
                .interval(interval.name())
                .source(series.getSource())
                .currency(series.getCurrency())
                .points(points)
                .limitations(series.getLimitations())
                .build();
    }

    private ChartSeries getUsDailyChartSeries(String symbol, ChartInterval interval) {
        List<InvestChartDto.CandlePoint> points = kisInvestPriceService.getOverseasDailyCandles(
                symbol,
                resolveHistoryStartDate(interval)
        );
        if (points != null && !points.isEmpty()) {
            return ChartSeries.builder()
                    .source("KIS")
                    .currency("USD")
                    .points(points)
                    .limitations(List.of("US chart uses KIS daily history and server-side weekly/monthly aggregation."))
                    .build();
        }

        InvestAssistantDto.PriceSnapshot snapshot = tryGetUsSnapshot(symbol);
        if (snapshot != null) {
            return ChartSeries.builder()
                    .source("KIS_SNAPSHOT_FALLBACK")
                    .currency("USD")
                    .points(List.of(toSinglePoint(snapshot)))
                    .limitations(List.of(
                            "US chart fell back to a single KIS snapshot candle because KIS daily history was unavailable."))
                    .build();
        }

        throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                "US chart data is empty for symbol: " + symbol);
    }

    private ChartSeries getKrDailyChartSeries(String symbol, ChartInterval interval) {
        List<InvestChartDto.CandlePoint> points = kisInvestPriceService.getDomesticDailyCandles(
                symbol,
                resolveHistoryStartDate(interval)
        );
        if (points == null || points.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "KR chart data is empty for symbol: " + symbol);
        }
        return ChartSeries.builder()
                .source("KIS")
                .currency("KRW")
                .points(points)
                .limitations(List.of("KR chart uses KIS daily history and server-side weekly/monthly aggregation."))
                .build();
    }

    private LocalDate resolveHistoryStartDate(ChartInterval interval) {
        LocalDate today = LocalDate.now();
        if (interval == ChartInterval.MONTH) {
            return today.minusYears(MONTH_HISTORY_YEARS);
        }
        if (interval == ChartInterval.WEEK) {
            return today.minusYears(WEEK_HISTORY_YEARS);
        }
        return today.minusMonths(6);
    }

    private InvestAssistantDto.PriceSnapshot tryGetUsSnapshot(String symbol) {
        try {
            return kisInvestPriceService.getPriceSnapshot(InvestMarket.US, symbol);
        } catch (BusinessLogicException ex) {
            return null;
        }
    }

    private InvestChartDto.CandlePoint toSinglePoint(InvestAssistantDto.PriceSnapshot snapshot) {
        BigDecimal close = snapshot.getPrice();
        BigDecimal open = snapshot.getOpen() == null ? close : snapshot.getOpen();
        BigDecimal high = snapshot.getHigh() == null ? max(open, close) : snapshot.getHigh();
        BigDecimal low = snapshot.getLow() == null ? min(open, close) : snapshot.getLow();

        return InvestChartDto.CandlePoint.builder()
                .tradingDate(snapshot.getAsOfDate())
                .open(open)
                .high(high)
                .low(low)
                .close(close)
                .volume(snapshot.getVolume())
                .build();
    }

    List<InvestChartDto.CandlePoint> aggregate(List<InvestChartDto.CandlePoint> dailyPoints, ChartInterval interval) {
        if (dailyPoints == null || dailyPoints.isEmpty()) {
            return List.of();
        }

        List<InvestChartDto.CandlePoint> sorted = new ArrayList<>(dailyPoints);
        sorted.sort(Comparator.comparing(InvestChartDto.CandlePoint::getTradingDate));

        if (interval == ChartInterval.DAY) {
            return tail(sorted, DEFAULT_DAY_POINTS);
        }

        Map<String, MutableCandle> grouped = new LinkedHashMap<>();
        for (InvestChartDto.CandlePoint point : sorted) {
            if (point.getTradingDate() == null) {
                continue;
            }
            LocalDate date = LocalDate.parse(point.getTradingDate());
            String key = interval == ChartInterval.WEEK
                    ? date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
                    : date.withDayOfMonth(1).toString();

            MutableCandle bucket = grouped.get(key);
            if (bucket == null) {
                grouped.put(key, MutableCandle.from(point));
                continue;
            }
            bucket.high = max(bucket.high, point.getHigh());
            bucket.low = min(bucket.low, point.getLow());
            bucket.close = point.getClose();
            bucket.volume = add(bucket.volume, point.getVolume());
        }

        List<InvestChartDto.CandlePoint> aggregated = new ArrayList<>();
        for (Map.Entry<String, MutableCandle> entry : grouped.entrySet()) {
            MutableCandle candle = entry.getValue();
            aggregated.add(InvestChartDto.CandlePoint.builder()
                    .tradingDate(entry.getKey())
                    .open(candle.open)
                    .high(candle.high)
                    .low(candle.low)
                    .close(candle.close)
                    .volume(candle.volume)
                    .build());
        }
        return tail(aggregated, DEFAULT_AGGREGATED_POINTS);
    }

    private List<InvestChartDto.CandlePoint> tail(List<InvestChartDto.CandlePoint> points, int maxSize) {
        if (points.size() <= maxSize) {
            return points;
        }
        return new ArrayList<>(points.subList(points.size() - maxSize, points.size()));
    }

    private BigDecimal max(BigDecimal left, BigDecimal right) {
        if (left == null) return right;
        if (right == null) return left;
        return left.max(right);
    }

    private BigDecimal min(BigDecimal left, BigDecimal right) {
        if (left == null) return right;
        if (right == null) return left;
        return left.min(right);
    }

    private BigDecimal add(BigDecimal left, BigDecimal right) {
        if (left == null) return right;
        if (right == null) return left;
        return left.add(right);
    }

    enum ChartInterval {
        DAY,
        WEEK,
        MONTH;

        static ChartInterval from(String value) {
            if (value == null || value.isBlank()) {
                return DAY;
            }
            try {
                return ChartInterval.valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE,
                        "interval must be DAY, WEEK, or MONTH");
            }
        }
    }

    @Getter
    @Builder
    @AllArgsConstructor
    static class ChartSeries {
        private String source;
        private String currency;
        private List<InvestChartDto.CandlePoint> points;
        private List<String> limitations;
    }

    static class MutableCandle {
        private BigDecimal open;
        private BigDecimal high;
        private BigDecimal low;
        private BigDecimal close;
        private BigDecimal volume;

        static MutableCandle from(InvestChartDto.CandlePoint point) {
            MutableCandle candle = new MutableCandle();
            candle.open = point.getOpen();
            candle.high = point.getHigh();
            candle.low = point.getLow();
            candle.close = point.getClose();
            candle.volume = point.getVolume();
            return candle;
        }
    }
}
