package community.invest.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import community.common.http.ExternalApiResponseReader;
import community.common.http.ExternalApiRestTemplateFactory;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.config.InvestProperties;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV3Dto;
import lombok.AllArgsConstructor;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class DartFinancialStatementService {

    private static final String FS_DIV_CONSOLIDATED = "CFS";
    private static final String FS_DIV_SEPARATE = "OFS";
    private static final String REPORT_CODE_ANNUAL = "11011";
    private static final String REPORT_CODE_Q1 = "11013";
    private static final String REPORT_CODE_HALF = "11012";
    private static final String REPORT_CODE_Q3 = "11014";
    private static final int CONNECT_TIMEOUT_MS = 2_000;
    private static final int READ_TIMEOUT_MS = 10_000;
    private static final int DART_JSON_MAX_BYTES = 2 * 1024 * 1024;

    private final DartCompanyDirectoryService dartCompanyDirectoryService;
    private final InvestProperties investProperties;
    private final RestTemplate restTemplate = ExternalApiRestTemplateFactory.create(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS);
    private final ObjectMapper objectMapper = new ObjectMapper();

    public DartAnalysisResult getLatestAnnualSummary(String stockCode) {
        DartCompanyDirectoryService.DartCompany company = dartCompanyDirectoryService.getByStockCode(stockCode);

        int startYear = LocalDate.now().getYear() - 1;
        List<InvestAssistantDto.FinancialSummary> annualSummaries = new ArrayList<>();

        for (int year = startYear; year >= startYear - 2; year--) {
            InvestAssistantDto.FinancialSummary summary = fetchSummary(company, year, REPORT_CODE_ANNUAL);
            if (summary != null) {
                annualSummaries.add(summary);
            }
        }

        if (annualSummaries.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.INVEST_DATA_NOT_FOUND,
                    "DART 연간 재무제표를 찾을 수 없습니다. 종목코드: " + stockCode);
        }

        InvestAssistantDto.FinancialSummary latest = annualSummaries.get(0);
        InvestAssistantDto.FinancialSummary previous = annualSummaries.size() > 1 ? annualSummaries.get(1) : null;
        DividendData dividendData = fetchDividendData(company, latest.getBusinessYear());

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
                .operatingIncomeGrowthRate(calculateGrowthRate(
                        latest.getOperatingIncome(), previous == null ? null : previous.getOperatingIncome()))
                .netIncomeGrowthRate(calculateGrowthRate(
                        latest.getNetIncome(), previous == null ? null : previous.getNetIncome()))
                .profitMargin(calculateRatio(latest.getOperatingIncome(), latest.getRevenue()))
                .returnOnEquity(calculateRatio(latest.getNetIncome(), latest.getTotalEquity()))
                .dividendPerShare(dividendData == null ? null : dividendData.getDividendPerShare())
                .dividendGrowthRate(dividendData == null ? null : dividendData.getDividendGrowthRate())
                .dividendPayoutRatio(dividendData == null ? null : dividendData.getDividendPayoutRatio())
                .build();

        return new DartAnalysisResult(
                company.getCorpName(),
                merged,
                annualSummaries,
                dividendData,
                fetchRecentQuarterlyEarnings(company));
    }

    private InvestAssistantDto.FinancialSummary fetchSummary(
            DartCompanyDirectoryService.DartCompany company,
            int businessYear,
            String reportCode) {
        InvestAssistantDto.FinancialSummary consolidated =
                fetchSummary(company, businessYear, reportCode, FS_DIV_CONSOLIDATED);
        if (consolidated != null) {
            return consolidated;
        }
        return fetchSummary(company, businessYear, reportCode, FS_DIV_SEPARATE);
    }

    private InvestAssistantDto.FinancialSummary fetchSummary(
            DartCompanyDirectoryService.DartCompany company,
            int businessYear,
            String reportCode,
            String fsDiv) {
        String uri = UriComponentsBuilder.fromHttpUrl(investProperties.getDart().getBaseUrl() + "/fnlttSinglAcntAll.json")
                .queryParam("crtfc_key", investProperties.getDart().getApiKey())
                .queryParam("corp_code", company.getCorpCode())
                .queryParam("bsns_year", businessYear)
                .queryParam("reprt_code", reportCode)
                .queryParam("fs_div", fsDiv)
                .build()
                .toUriString();

        DartFinancialResponse response = readDartResponse(uri, DartFinancialResponse.class);
        if (response == null) {
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR, "DART 재무제표 API 응답이 비어 있습니다.");
        }

        if (!"000".equals(response.getStatus())) {
            if ("013".equals(response.getStatus()) || "014".equals(response.getStatus())) {
                return null;
            }
            log.warn("DART financial response error. year={}, corp={}, reportCode={}, fsDiv={}, status={}, messageLength={}",
                    businessYear, company.getCorpCode(), reportCode, fsDiv, response.getStatus(), safeLength(response.getMessage()));
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "DART 재무제표 API 오류가 발생했습니다. 잠시 후 다시 시도해주세요.");
        }

        if (response.getList() == null || response.getList().isEmpty()) {
            return null;
        }

        StatementIndex statementIndex = new StatementIndex(response.getList());
        BigDecimal liabilities = statementIndex.findAmount("부채총계");
        BigDecimal equity = statementIndex.findAmount("자본총계");
        BigDecimal currentAssets = statementIndex.findAmount("유동자산");
        BigDecimal currentLiabilities = statementIndex.findAmount("유동부채");

        return InvestAssistantDto.FinancialSummary.builder()
                .source("DART-" + fsDiv)
                .businessYear(businessYear)
                .reportCode(reportCode)
                .revenue(statementIndex.findFirstAmount("매출액", "영업수익"))
                .operatingIncome(statementIndex.findAmount("영업이익"))
                .netIncome(statementIndex.findFirstAmount("당기순이익", "당기순이익(손실)"))
                .totalAssets(statementIndex.findAmount("자산총계"))
                .totalLiabilities(liabilities)
                .totalEquity(equity)
                .currentAssets(currentAssets)
                .currentLiabilities(currentLiabilities)
                .debtRatio(calculateRatio(liabilities, equity))
                .currentRatio(calculateRatio(currentAssets, currentLiabilities))
                .build();
    }

    private DividendData fetchDividendData(DartCompanyDirectoryService.DartCompany company, Integer businessYear) {
        if (businessYear == null) {
            return null;
        }

        String uri = UriComponentsBuilder.fromHttpUrl(investProperties.getDart().getBaseUrl() + "/alotMatter.json")
                .queryParam("crtfc_key", investProperties.getDart().getApiKey())
                .queryParam("corp_code", company.getCorpCode())
                .queryParam("bsns_year", businessYear)
                .queryParam("reprt_code", REPORT_CODE_ANNUAL)
                .build()
                .toUriString();

        DartDividendResponse response = readDartResponse(uri, DartDividendResponse.class);
        if (response == null) {
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR, "DART 배당 API 응답이 비어 있습니다.");
        }

        if (!"000".equals(response.getStatus())) {
            if ("013".equals(response.getStatus()) || "014".equals(response.getStatus())) {
                return null;
            }
            log.warn("DART dividend response error. year={}, corp={}, status={}, messageLength={}",
                    businessYear, company.getCorpCode(), response.getStatus(), safeLength(response.getMessage()));
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "DART 배당 API 오류가 발생했습니다. 잠시 후 다시 시도해주세요.");
        }

        if (response.getList() == null || response.getList().isEmpty()) {
            return null;
        }

        DividendIndex dividendIndex = new DividendIndex(response.getList());
        BigDecimal currentDps = dividendIndex.findCurrent("주당 현금배당금(원)", "보통주");
        BigDecimal previousDps = dividendIndex.findPrevious("주당 현금배당금(원)", "보통주");
        BigDecimal currentPayoutRatio = dividendIndex.findCurrent("현금배당성향(%)", null);

        List<InvestAssistantV3Dto.DividendHistoryPoint> history = new ArrayList<>();
        history.add(InvestAssistantV3Dto.DividendHistoryPoint.builder()
                .businessYear(businessYear)
                .dividendPerShare(currentDps)
                .reportedDividendYield(dividendIndex.findCurrent("현금배당수익률(%)", "보통주"))
                .build());
        history.add(InvestAssistantV3Dto.DividendHistoryPoint.builder()
                .businessYear(businessYear - 1)
                .dividendPerShare(previousDps)
                .reportedDividendYield(dividendIndex.findPrevious("현금배당수익률(%)", "보통주"))
                .build());
        history.add(InvestAssistantV3Dto.DividendHistoryPoint.builder()
                .businessYear(businessYear - 2)
                .dividendPerShare(dividendIndex.findTwoYearsAgo("주당 현금배당금(원)", "보통주"))
                .reportedDividendYield(dividendIndex.findTwoYearsAgo("현금배당수익률(%)", "보통주"))
                .build());
        history.removeIf(point -> point.getDividendPerShare() == null && point.getReportedDividendYield() == null);

        return DividendData.builder()
                .businessYear(businessYear)
                .dividendPerShare(currentDps)
                .dividendGrowthRate(calculateGrowthRate(currentDps, previousDps))
                .dividendPayoutRatio(currentPayoutRatio)
                .history(history)
                .build();
    }

    private List<InvestAssistantV3Dto.KrQuarterlyEarningsPoint> fetchRecentQuarterlyEarnings(
            DartCompanyDirectoryService.DartCompany company) {
        int currentYear = LocalDate.now().getYear();
        List<QuarterAccumulator> cumulativePoints = new ArrayList<>();

        for (int year = currentYear; year >= currentYear - 1; year--) {
            addQuarterAccumulator(cumulativePoints, company, year, REPORT_CODE_Q1);
            addQuarterAccumulator(cumulativePoints, company, year, REPORT_CODE_HALF);
            addQuarterAccumulator(cumulativePoints, company, year, REPORT_CODE_Q3);
            addQuarterAccumulator(cumulativePoints, company, year, REPORT_CODE_ANNUAL);
        }

        cumulativePoints.sort(Comparator.comparing(QuarterAccumulator::getBusinessYear)
                .thenComparing(QuarterAccumulator::getQuarterOrder));

        List<InvestAssistantV3Dto.KrQuarterlyEarningsPoint> quarterly = new ArrayList<>();
        QuarterAccumulator previous = null;
        InvestAssistantV3Dto.KrQuarterlyEarningsPoint previousQuarterPoint = null;
        for (QuarterAccumulator current : cumulativePoints) {
            InvestAssistantV3Dto.KrQuarterlyEarningsPoint point = toQuarterlyPoint(current, previous, previousQuarterPoint);
            quarterly.add(point);
            if (point != null) {
                previousQuarterPoint = point;
            }
            previous = current;
        }

        quarterly.removeIf(Objects::isNull);
        if (quarterly.size() <= 4) {
            return quarterly;
        }
        return quarterly.subList(quarterly.size() - 4, quarterly.size());
    }

    private void addQuarterAccumulator(
            List<QuarterAccumulator> target,
            DartCompanyDirectoryService.DartCompany company,
            int businessYear,
            String reportCode) {
        InvestAssistantDto.FinancialSummary summary = fetchSummary(company, businessYear, reportCode);
        if (summary == null) {
            return;
        }

        target.add(new QuarterAccumulator(
                businessYear,
                resolveQuarterLabel(reportCode),
                resolveQuarterOrder(reportCode),
                summary.getRevenue(),
                summary.getOperatingIncome(),
                summary.getNetIncome()));
    }

    private <T> T readDartResponse(String uri, Class<T> responseType) {
        try {
            String body = ExternalApiResponseReader.getForUtf8(restTemplate, uri, null, DART_JSON_MAX_BYTES);
            if (!StringUtils.hasText(body)) {
                return null;
            }
            return objectMapper.readValue(body, responseType);
        } catch (BusinessLogicException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "DART API ?묐떟???댁꽍?섏? 紐삵뻽?듬땲??");
        }
    }

    private InvestAssistantV3Dto.KrQuarterlyEarningsPoint toQuarterlyPoint(
            QuarterAccumulator current,
            QuarterAccumulator previous,
            InvestAssistantV3Dto.KrQuarterlyEarningsPoint previousQuarterPoint) {
        BigDecimal revenue = deriveQuarterAmount(current.getRevenue(), previous == null ? null : previous.getRevenue());
        BigDecimal operatingIncome = deriveQuarterAmount(
                current.getOperatingIncome(), previous == null ? null : previous.getOperatingIncome());
        BigDecimal netIncome = deriveQuarterAmount(current.getNetIncome(), previous == null ? null : previous.getNetIncome());

        if (revenue == null && operatingIncome == null && netIncome == null) {
            return null;
        }

        return InvestAssistantV3Dto.KrQuarterlyEarningsPoint.builder()
                .periodLabel(current.getBusinessYear() + " " + current.getQuarterLabel())
                .businessYear(current.getBusinessYear())
                .quarter(current.getQuarterLabel())
                .revenue(revenue)
                .revenueQoq(calculateGrowthRate(revenue, previousQuarterPoint == null ? null : previousQuarterPoint.getRevenue()))
                .operatingIncome(operatingIncome)
                .operatingIncomeQoq(calculateGrowthRate(
                        operatingIncome, previousQuarterPoint == null ? null : previousQuarterPoint.getOperatingIncome()))
                .netIncome(netIncome)
                .netIncomeQoq(calculateGrowthRate(netIncome, previousQuarterPoint == null ? null : previousQuarterPoint.getNetIncome()))
                .operatingMargin(calculateRatio(operatingIncome, revenue))
                .netMargin(calculateRatio(netIncome, revenue))
                .build();
    }

    private BigDecimal deriveQuarterAmount(BigDecimal currentCumulative, BigDecimal previousCumulative) {
        if (currentCumulative == null) {
            return null;
        }
        if (previousCumulative == null) {
            return currentCumulative;
        }
        return currentCumulative.subtract(previousCumulative);
    }

    private String resolveQuarterLabel(String reportCode) {
        if (REPORT_CODE_Q1.equals(reportCode)) {
            return "1분기";
        }
        if (REPORT_CODE_HALF.equals(reportCode)) {
            return "2분기";
        }
        if (REPORT_CODE_Q3.equals(reportCode)) {
            return "3분기";
        }
        return "4분기";
    }

    private int resolveQuarterOrder(String reportCode) {
        if (REPORT_CODE_Q1.equals(reportCode)) {
            return 1;
        }
        if (REPORT_CODE_HALF.equals(reportCode)) {
            return 2;
        }
        if (REPORT_CODE_Q3.equals(reportCode)) {
            return 3;
        }
        return 4;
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

    private static BigDecimal parseAmount(String rawValue) {
        if (!StringUtils.hasText(rawValue)) {
            return null;
        }
        String normalized = rawValue.replace(",", "").trim();
        if (normalized.isEmpty() || "-".equals(normalized)) {
            return null;
        }
        return new BigDecimal(normalized);
    }

    private static int safeLength(String value) {
        return value == null ? 0 : value.length();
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
    }

    private static class DividendIndex {
        private final List<DartDividendItem> items;

        private DividendIndex(List<DartDividendItem> items) {
            this.items = items;
        }

        private BigDecimal findCurrent(String section, String stockKind) {
            return items.stream()
                    .filter(item -> matches(item, section, stockKind))
                    .map(item -> parseAmount(item.getCurrentValue()))
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
        }

        private BigDecimal findPrevious(String section, String stockKind) {
            return items.stream()
                    .filter(item -> matches(item, section, stockKind))
                    .map(item -> parseAmount(item.getPreviousValue()))
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
        }

        private BigDecimal findTwoYearsAgo(String section, String stockKind) {
            return items.stream()
                    .filter(item -> matches(item, section, stockKind))
                    .map(item -> parseAmount(item.getTwoYearsAgoValue()))
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(null);
        }

        private boolean matches(DartDividendItem item, String section, String stockKind) {
            if (!normalizeKey(item.getSection()).equals(normalizeKey(section))) {
                return false;
            }
            if (!StringUtils.hasText(stockKind)) {
                return !StringUtils.hasText(item.getStockKind()) || "보통주".equals(item.getStockKind());
            }
            return stockKind.equals(item.getStockKind());
        }

        private String normalizeKey(String value) {
            return value == null ? "" : value.replace(" ", "").trim();
        }
    }

    @Getter
    @RequiredArgsConstructor
    public static class DartAnalysisResult {
        private final String companyName;
        private final InvestAssistantDto.FinancialSummary summary;
        private final List<InvestAssistantDto.FinancialSummary> annualSummaries;
        private final DividendData dividendData;
        private final List<InvestAssistantV3Dto.KrQuarterlyEarningsPoint> quarterlyEarnings;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class DividendData {
        private final Integer businessYear;
        private final BigDecimal dividendPerShare;
        private final BigDecimal dividendGrowthRate;
        private final BigDecimal dividendPayoutRatio;
        private final List<InvestAssistantV3Dto.DividendHistoryPoint> history;
    }

    @Getter
    @RequiredArgsConstructor
    private static class QuarterAccumulator {
        private final Integer businessYear;
        private final String quarterLabel;
        private final Integer quarterOrder;
        private final BigDecimal revenue;
        private final BigDecimal operatingIncome;
        private final BigDecimal netIncome;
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
    private static class DartDividendResponse {
        private String status;
        private String message;
        private List<DartDividendItem> list;

        @JsonProperty("message")
        public void setMessage(String message) {
            this.message = message;
        }

        @JsonProperty("status")
        public void setStatus(String status) {
            this.status = status;
        }

        @JsonProperty("list")
        public void setList(List<DartDividendItem> list) {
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

    @Getter
    @JsonIgnoreProperties(ignoreUnknown = true)
    private static class DartDividendItem {
        @JsonProperty("se")
        private String section;

        @JsonProperty("stock_knd")
        private String stockKind;

        @JsonProperty("thstrm")
        private String currentValue;

        @JsonProperty("frmtrm")
        private String previousValue;

        @JsonProperty("lwfr")
        private String twoYearsAgoValue;
    }
}
