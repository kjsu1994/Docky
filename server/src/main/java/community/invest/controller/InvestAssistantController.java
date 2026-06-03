package community.invest.controller;

import community.common.dto.SingleResponseDto;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import community.invest.dto.InvestAssistantV3Dto;
import community.invest.dto.InvestChartDto;
import community.invest.dto.InvestPortfolioDto;
import community.invest.service.InvestAssistantService;
import community.invest.service.InvestAssistantV2Service;
import community.invest.service.InvestAssistantV3Service;
import community.invest.service.InvestChartService;
import community.invest.service.InvestPortfolioService;
import community.invest.service.InvestSymbolSearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Positive;
@RestController
@Validated
@RequestMapping("/invest")
@RequiredArgsConstructor
public class InvestAssistantController {

    private static final int SYMBOL_MAX_LENGTH = 20;
    private static final int SYMBOL_QUERY_MAX_LENGTH = 80;
    private static final int CHART_INTERVAL_MAX_LENGTH = 10;

    private final InvestAssistantService investAssistantService;
    private final InvestAssistantV2Service investAssistantV2Service;
    private final InvestAssistantV3Service investAssistantV3Service;
    private final InvestChartService investChartService;
    private final InvestSymbolSearchService investSymbolSearchService;
    private final InvestPortfolioService investPortfolioService;

    @GetMapping("/analysis")
    public ResponseEntity<SingleResponseDto<InvestAssistantDto.AnalysisResponse>> getAnalysis(
            @RequestParam("market") @Pattern(regexp = "KR|US", message = "market은 KR 또는 US여야 합니다.") String market,
            @RequestParam("symbol") @NotBlank(message = "종목코드를 입력해주세요.") String symbol) {
        return ResponseEntity.ok(new SingleResponseDto<>(investAssistantService.analyze(market, normalizeSymbol(symbol))));
    }

    @GetMapping("/analysis/v2")
    public ResponseEntity<SingleResponseDto<InvestAssistantV2Dto.AnalysisResponse>> getAnalysisV2(
            @RequestParam("market") @Pattern(regexp = "KR|US", message = "market은 KR 또는 US여야 합니다.") String market,
            @RequestParam("symbol") @NotBlank(message = "종목코드를 입력해주세요.") String symbol) {
        return ResponseEntity.ok(new SingleResponseDto<>(
                investAssistantV2Service.analyze(market, normalizeSymbol(symbol))));
    }

    @GetMapping("/analysis/v3")
    public ResponseEntity<SingleResponseDto<InvestAssistantV3Dto.AnalysisResponse>> getAnalysisV3(
            @RequestParam("market") @Pattern(regexp = "KR|US", message = "market은 KR 또는 US여야 합니다.") String market,
            @RequestParam("symbol") @NotBlank(message = "종목코드를 입력해주세요.") String symbol) {
        return ResponseEntity.ok(new SingleResponseDto<>(
                investAssistantV3Service.analyze(market, normalizeSymbol(symbol))));
    }

    @GetMapping("/chart")
    public ResponseEntity<SingleResponseDto<InvestChartDto.ChartResponse>> getChart(
            @RequestParam("market") @Pattern(regexp = "KR|US", message = "market은 KR 또는 US여야 합니다.") String market,
            @RequestParam("symbol") @NotBlank(message = "종목코드를 입력해주세요.") String symbol,
            @RequestParam(name = "interval", required = false) String interval) {
        return ResponseEntity.ok(new SingleResponseDto<>(
                investChartService.getChart(market, normalizeSymbol(symbol), normalizeInterval(interval))));
    }

    @GetMapping("/symbols/suggest")
    public ResponseEntity<SingleResponseDto<InvestAssistantDto.SymbolSuggestResponse>> suggestSymbols(
            @RequestParam("market") @Pattern(regexp = "KR|US", message = "market은 KR 또는 US여야 합니다.") String market,
            @RequestParam("query") @NotBlank(message = "검색어를 입력해주세요.") String query,
            @RequestParam(name = "limit", required = false) Integer limit) {
        return ResponseEntity.ok(new SingleResponseDto<>(
                investSymbolSearchService.suggest(market, normalizeSymbolQuery(query), limit)));
    }

    @GetMapping("/portfolio")
    public ResponseEntity<SingleResponseDto<InvestPortfolioDto.PortfolioResponse>> getPortfolio() {
        return ResponseEntity.ok(new SingleResponseDto<>(investPortfolioService.getPortfolio()));
    }

    @PostMapping("/portfolio")
    public ResponseEntity<SingleResponseDto<InvestPortfolioDto.Response>> savePortfolioItem(
            @Valid @RequestBody InvestPortfolioDto.Post requestBody) {
        return new ResponseEntity<>(
                new SingleResponseDto<>(investPortfolioService.saveItem(requestBody)),
                HttpStatus.CREATED
        );
    }

    @PatchMapping("/portfolio/{item-id}")
    public ResponseEntity<SingleResponseDto<InvestPortfolioDto.Response>> updatePortfolioItem(
            @PathVariable("item-id") @Positive Long itemId,
            @Valid @RequestBody InvestPortfolioDto.Patch requestBody) {
        return ResponseEntity.ok(new SingleResponseDto<>(investPortfolioService.updateItem(itemId, requestBody)));
    }

    @DeleteMapping("/portfolio/{item-id}")
    public ResponseEntity<Void> deletePortfolioItem(@PathVariable("item-id") @Positive Long itemId) {
        investPortfolioService.deleteItem(itemId);
        return ResponseEntity.noContent().build();
    }

    private String normalizeSymbol(String rawSymbol) {
        if (!StringUtils.hasText(rawSymbol)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "종목코드를 입력해주세요.");
        }
        String symbol = rawSymbol.trim();
        if (symbol.length() > SYMBOL_MAX_LENGTH) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE,
                    "종목코드는 " + SYMBOL_MAX_LENGTH + "자 이하로 입력해주세요.");
        }
        return symbol;
    }

    private String normalizeSymbolQuery(String rawQuery) {
        if (!StringUtils.hasText(rawQuery)) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE, "검색어를 입력해주세요.");
        }
        String query = rawQuery.trim();
        if (query.length() > SYMBOL_QUERY_MAX_LENGTH) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE,
                    "검색어는 " + SYMBOL_QUERY_MAX_LENGTH + "자 이하로 입력해주세요.");
        }
        return query;
    }

    private String normalizeInterval(String rawInterval) {
        if (!StringUtils.hasText(rawInterval)) {
            return rawInterval;
        }
        String interval = rawInterval.trim();
        if (interval.length() > CHART_INTERVAL_MAX_LENGTH) {
            throw new BusinessLogicException(ExceptionCode.INVALID_INPUT_VALUE,
                    "차트 주기는 " + CHART_INTERVAL_MAX_LENGTH + "자 이하로 입력해주세요.");
        }
        return interval;
    }
}
