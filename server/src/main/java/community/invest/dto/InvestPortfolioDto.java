package community.invest.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import community.invest.entity.InvestPortfolioItem;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class InvestPortfolioDto {

    @Getter
    @Setter
    @NoArgsConstructor
    public static class Post {
        @NotBlank(message = "시장을 선택해 주세요.")
        @Pattern(regexp = "KR|US", message = "market은 KR 또는 US여야 합니다.")
        private String market;

        @NotBlank(message = "종목코드를 입력해 주세요.")
        @Size(max = 20, message = "종목코드는 20자 이하로 입력해 주세요.")
        private String symbol;

        @JsonProperty("company_name")
        @JsonAlias("companyName")
        @Size(max = 120, message = "회사명은 120자 이하로 입력해 주세요.")
        private String companyName;

        @JsonProperty("item_type")
        @JsonAlias("itemType")
        private InvestPortfolioItem.ItemType itemType;

        @DecimalMin(value = "0.0", inclusive = true, message = "수량은 0 이상이어야 합니다.")
        @Digits(integer = 16, fraction = 8, message = "수량 형식이 올바르지 않습니다.")
        private BigDecimal quantity;

        @JsonProperty("average_price")
        @JsonAlias("averagePrice")
        @DecimalMin(value = "0.0", inclusive = true, message = "평균단가는 0 이상이어야 합니다.")
        @Digits(integer = 16, fraction = 8, message = "평균단가 형식이 올바르지 않습니다.")
        private BigDecimal averagePrice;

        @JsonProperty("planned_amount")
        @JsonAlias("plannedAmount")
        @DecimalMin(value = "0.0", inclusive = true, message = "매수 예정금액은 0 이상이어야 합니다.")
        @Digits(integer = 18, fraction = 4, message = "매수 예정금액 형식이 올바르지 않습니다.")
        private BigDecimal plannedAmount;

        @JsonProperty("target_allocation_percent")
        @JsonAlias("targetAllocationPercent")
        @DecimalMin(value = "0.0", inclusive = true, message = "허용 비중은 0 이상이어야 합니다.")
        @DecimalMax(value = "100.0", inclusive = true, message = "허용 비중은 100% 이하로 입력해 주세요.")
        @Digits(integer = 3, fraction = 4, message = "허용 비중 형식이 올바르지 않습니다.")
        private BigDecimal targetAllocationPercent;

        @JsonProperty("risk_budget_percent")
        @JsonAlias("riskBudgetPercent")
        @DecimalMin(value = "0.0", inclusive = true, message = "손실 예산은 0 이상이어야 합니다.")
        @DecimalMax(value = "100.0", inclusive = true, message = "손실 예산은 100% 이하로 입력해 주세요.")
        @Digits(integer = 3, fraction = 4, message = "손실 예산 형식이 올바르지 않습니다.")
        private BigDecimal riskBudgetPercent;

        @JsonProperty("alert_above_price")
        @JsonAlias("alertAbovePrice")
        @DecimalMin(value = "0.0", inclusive = true, message = "상단 알림가는 0 이상이어야 합니다.")
        @Digits(integer = 16, fraction = 8, message = "상단 알림가 형식이 올바르지 않습니다.")
        private BigDecimal alertAbovePrice;

        @JsonProperty("alert_below_price")
        @JsonAlias("alertBelowPrice")
        @DecimalMin(value = "0.0", inclusive = true, message = "하단 알림가는 0 이상이어야 합니다.")
        @Digits(integer = 16, fraction = 8, message = "하단 알림가 형식이 올바르지 않습니다.")
        private BigDecimal alertBelowPrice;

        @Size(max = 500, message = "메모는 500자 이하로 입력해 주세요.")
        private String memo;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    public static class Patch {
        @JsonProperty("company_name")
        @JsonAlias("companyName")
        @Size(max = 120, message = "회사명은 120자 이하로 입력해 주세요.")
        private String companyName;

        @JsonProperty("item_type")
        @JsonAlias("itemType")
        private InvestPortfolioItem.ItemType itemType;

        @DecimalMin(value = "0.0", inclusive = true, message = "수량은 0 이상이어야 합니다.")
        @Digits(integer = 16, fraction = 8, message = "수량 형식이 올바르지 않습니다.")
        private BigDecimal quantity;

        @JsonProperty("average_price")
        @JsonAlias("averagePrice")
        @DecimalMin(value = "0.0", inclusive = true, message = "평균단가는 0 이상이어야 합니다.")
        @Digits(integer = 16, fraction = 8, message = "평균단가 형식이 올바르지 않습니다.")
        private BigDecimal averagePrice;

        @JsonProperty("planned_amount")
        @JsonAlias("plannedAmount")
        @DecimalMin(value = "0.0", inclusive = true, message = "매수 예정금액은 0 이상이어야 합니다.")
        @Digits(integer = 18, fraction = 4, message = "매수 예정금액 형식이 올바르지 않습니다.")
        private BigDecimal plannedAmount;

        @JsonProperty("target_allocation_percent")
        @JsonAlias("targetAllocationPercent")
        @DecimalMin(value = "0.0", inclusive = true, message = "허용 비중은 0 이상이어야 합니다.")
        @DecimalMax(value = "100.0", inclusive = true, message = "허용 비중은 100% 이하로 입력해 주세요.")
        @Digits(integer = 3, fraction = 4, message = "허용 비중 형식이 올바르지 않습니다.")
        private BigDecimal targetAllocationPercent;

        @JsonProperty("risk_budget_percent")
        @JsonAlias("riskBudgetPercent")
        @DecimalMin(value = "0.0", inclusive = true, message = "손실 예산은 0 이상이어야 합니다.")
        @DecimalMax(value = "100.0", inclusive = true, message = "손실 예산은 100% 이하로 입력해 주세요.")
        @Digits(integer = 3, fraction = 4, message = "손실 예산 형식이 올바르지 않습니다.")
        private BigDecimal riskBudgetPercent;

        @JsonProperty("alert_above_price")
        @JsonAlias("alertAbovePrice")
        @DecimalMin(value = "0.0", inclusive = true, message = "상단 알림가는 0 이상이어야 합니다.")
        @Digits(integer = 16, fraction = 8, message = "상단 알림가 형식이 올바르지 않습니다.")
        private BigDecimal alertAbovePrice;

        @JsonProperty("alert_below_price")
        @JsonAlias("alertBelowPrice")
        @DecimalMin(value = "0.0", inclusive = true, message = "하단 알림가는 0 이상이어야 합니다.")
        @Digits(integer = 16, fraction = 8, message = "하단 알림가 형식이 올바르지 않습니다.")
        private BigDecimal alertBelowPrice;

        @Size(max = 500, message = "메모는 500자 이하로 입력해 주세요.")
        private String memo;
    }

    @Getter
    @AllArgsConstructor
    public static class Response {
        private Long itemId;
        private String market;
        private String symbol;
        private String companyName;
        private InvestPortfolioItem.ItemType itemType;
        private BigDecimal quantity;
        private BigDecimal averagePrice;
        private BigDecimal plannedAmount;
        private BigDecimal targetAllocationPercent;
        private BigDecimal riskBudgetPercent;
        private BigDecimal alertAbovePrice;
        private BigDecimal alertBelowPrice;
        private String memo;
        private BigDecimal positionCost;
        private BigDecimal riskBudgetAmount;
        private BigDecimal currentPrice;
        private BigDecimal currentChangePercent;
        private BigDecimal currentValue;
        private BigDecimal unrealizedPnl;
        private BigDecimal unrealizedPnlPercent;
        private BigDecimal currentAllocationPercent;
        private String alertStatus;
        private List<String> alertMessages;
        private String quoteProvider;
        private String quoteAsOfDate;
        private LocalDateTime createdAt;
        private LocalDateTime modifiedAt;
    }

    @Getter
    @AllArgsConstructor
    public static class PortfolioResponse {
        private List<Response> items;
        private int itemCount;
        private BigDecimal totalPlannedAmount;
        private BigDecimal totalPositionCost;
        private BigDecimal totalCurrentValue;
        private List<String> providerWarnings;
    }
}
