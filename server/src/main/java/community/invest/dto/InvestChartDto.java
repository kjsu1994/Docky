package community.invest.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;

public class InvestChartDto {

    @Getter
    @Builder
    @AllArgsConstructor
    public static class ChartResponse {
        private String market;
        private String symbol;
        private String interval;
        private String source;
        private String currency;
        private List<CandlePoint> points;
        private List<String> limitations;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class CandlePoint {
        private String tradingDate;
        private BigDecimal open;
        private BigDecimal high;
        private BigDecimal low;
        private BigDecimal close;
        private BigDecimal volume;
    }
}
