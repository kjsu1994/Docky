package community.invest.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.config.InvestProperties;
import community.invest.dto.InvestAssistantDto;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class DartFinancialStatementService {

    private static final String REPORT_CODE_ANNUAL = "11011";

    private final DartCompanyDirectoryService dartCompanyDirectoryService;
    private final InvestProperties investProperties;
    private final RestTemplate restTemplate = new RestTemplate();

    public DartAnalysisResult getLatestAnnualSummary(String stockCode) {
        DartCompanyDirectoryService.DartCompany company = dartCompanyDirectoryService.getByStockCode(stockCode);

        int startYear = LocalDate.now().getYear() - 1;
        List<InvestAssistantDto.FinancialSummary> summaries = new ArrayList<>();

        // 최근 3개 연차를 조회해 growth와 건전성을 같이 계산한다. / Fetch recent annual snapshots for stable ratios.
        for (int year = startYear; year >= startYear - 2; year--) {
            InvestAssistantDto.FinancialSummary summary = fetchAnnualSummary(company, year);
            if (summary != null) {
                summaries.add(summary);
            }
        }

        if (summaries.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "No annual DART financial statement found for stock code: " + stockCode);
        }

        InvestAssistantDto.FinancialSummary latest = summaries.get(0);
        InvestAssistantDto.FinancialSummary previous = summaries.size() > 1 ? summaries.get(1) : null;

        InvestAssistantDto.FinancialSummary merged = InvestAssistantDto.FinancialSummary.builder()
                .source(latest.getSource())
                .businessYear(latest.getBusinessYear())
                .reportCode(latest.getReportCode())
                .revenue(latest.getRevenue())
                .operatingIncome(latest.getOperatingIncome())
                .netIncome(latest.getNetIncome())
                .totalAssets(latest.getTotalAssets())
                .totalLiabilities(latest.getTotalLiabilities())
                .totalEquity(latest.getTotalEquity())
                .currentAssets(latest.getCurrentAssets())
                .currentLiabilities(latest.getCurrentLiabilities())
                .debtRatio(latest.getDebtRatio())
                .currentRatio(latest.getCurrentRatio())
                .revenueGrowthRate(calculateGrowthRate(latest.getRevenue(), previous == null ? null : previous.getRevenue()))
                .build();

        return new DartAnalysisResult(company.getCorpName(), merged);
    }

    private InvestAssistantDto.FinancialSummary fetchAnnualSummary(
            DartCompanyDirectoryService.DartCompany company,
            int businessYear) {
        String uri = UriComponentsBuilder.fromHttpUrl(investProperties.getDart().getBaseUrl() + "/fnlttSinglAcntAll.json")
                .queryParam("crtfc_key", investProperties.getDart().getApiKey())
                .queryParam("corp_code", company.getCorpCode())
                .queryParam("bsns_year", businessYear)
                .queryParam("reprt_code", REPORT_CODE_ANNUAL)
                .queryParam("fs_div", "CFS")
                .build()
                .toUriString();

        DartFinancialResponse response = restTemplate.getForObject(uri, DartFinancialResponse.class);
        if (response == null) {
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR, "DART financial API returned empty response");
        }

        if (!"000".equals(response.getStatus())) {
            if ("013".equals(response.getStatus()) || "014".equals(response.getStatus())) {
                return null;
            }
            log.warn("DART financial response error. year={}, corp={}, status={}, message={}",
                    businessYear, company.getCorpCode(), response.getStatus(), response.getMessage());
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "DART financial API error: " + response.getMessage());
        }

        if (response.getList() == null || response.getList().isEmpty()) {
            return null;
        }

        StatementIndex statementIndex = new StatementIndex(response.getList());
        BigDecimal liabilities = statementIndex.findAmount("부채총계");
        BigDecimal equity = statementIndex.findAmount("자본총계");
        BigDecimal currentLiabilities = statementIndex.findAmount("유동부채");

        return InvestAssistantDto.FinancialSummary.builder()
                .source("DART")
                .businessYear(businessYear)
                .reportCode(REPORT_CODE_ANNUAL)
                .revenue(statementIndex.findFirstAmount("매출액", "영업수익"))
                .operatingIncome(statementIndex.findAmount("영업이익"))
                .netIncome(statementIndex.findFirstAmount("당기순이익", "당기순이익(손실)"))
                .totalAssets(statementIndex.findAmount("자산총계"))
                .totalLiabilities(liabilities)
                .totalEquity(equity)
                .currentAssets(statementIndex.findAmount("유동자산"))
                .currentLiabilities(currentLiabilities)
                .debtRatio(calculateRatio(liabilities, equity))
                .currentRatio(calculateRatio(statementIndex.findAmount("유동자산"), currentLiabilities))
                .build();
    }

    private BigDecimal calculateGrowthRate(BigDecimal currentValue, BigDecimal previousValue) {
        if (currentValue == null || previousValue == null || BigDecimal.ZERO.compareTo(previousValue) == 0) {
            return null;
        }
        return currentValue.subtract(previousValue)
                .multiply(BigDecimal.valueOf(100))
                .divide(previousValue, 2, RoundingMode.HALF_UP);
    }

    private BigDecimal calculateRatio(BigDecimal numerator, BigDecimal denominator) {
        if (numerator == null || denominator == null || BigDecimal.ZERO.compareTo(denominator) == 0) {
            return null;
        }
        return numerator.multiply(BigDecimal.valueOf(100))
                .divide(denominator, 2, RoundingMode.HALF_UP);
    }

    private static class StatementIndex {
        private final List<DartFinancialItem> items;

        private StatementIndex(List<DartFinancialItem> items) {
            this.items = items;
        }

        private BigDecimal findAmount(String accountName) {
            return items.stream()
                    .filter(item -> accountName.equals(item.getAccountName()))
                    .map(item -> parseAmount(item.getCurrentAmount()))
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
        }

        private BigDecimal findFirstAmount(String... accountNames) {
            for (String accountName : accountNames) {
                BigDecimal amount = findAmount(accountName);
                if (amount != null) {
                    return amount;
                }
            }
            return null;
        }

        private BigDecimal parseAmount(String rawValue) {
            if (!StringUtils.hasText(rawValue)) {
                return null;
            }
            String normalized = rawValue.replace(",", "").trim();
            if (normalized.isEmpty() || "-".equals(normalized)) {
                return null;
            }
            return new BigDecimal(normalized);
        }
    }

    @Getter
    @RequiredArgsConstructor
    public static class DartAnalysisResult {
        private final String companyName;
        private final InvestAssistantDto.FinancialSummary summary;
    }

    @Getter
    @JsonIgnoreProperties(ignoreUnknown = true)
    private static class DartFinancialResponse {
        private String status;
        private String message;
        private List<DartFinancialItem> list;

        @JsonProperty("message")
        public void setMessage(String message) {
            this.message = message;
        }

        @JsonProperty("status")
        public void setStatus(String status) {
            this.status = status;
        }

        @JsonProperty("list")
        public void setList(List<DartFinancialItem> list) {
            this.list = list;
        }
    }

    @Getter
    @JsonIgnoreProperties(ignoreUnknown = true)
    private static class DartFinancialItem {
        @JsonProperty("account_nm")
        private String accountName;

        @JsonProperty("thstrm_amount")
        private String currentAmount;
    }
}
