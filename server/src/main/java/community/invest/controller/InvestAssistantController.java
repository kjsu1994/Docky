package community.invest.controller;

import community.common.dto.SingleResponseDto;
import community.invest.dto.InvestAssistantDto;
import community.invest.dto.InvestAssistantV2Dto;
import community.invest.dto.InvestAssistantV3Dto;
import community.invest.dto.InvestChartDto;
import community.invest.service.InvestAssistantService;
import community.invest.service.InvestAssistantV2Service;
import community.invest.service.InvestAssistantV3Service;
import community.invest.service.InvestChartService;
import community.invest.service.InvestSymbolSearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import java.util.List;

@RestController
@Validated
@RequestMapping("/invest")
@RequiredArgsConstructor
public class InvestAssistantController {

    private final InvestAssistantService investAssistantService;
    private final InvestAssistantV2Service investAssistantV2Service;
    private final InvestAssistantV3Service investAssistantV3Service;
    private final InvestChartService investChartService;
    private final InvestSymbolSearchService investSymbolSearchService;

    @GetMapping("/analysis")
    public ResponseEntity<SingleResponseDto<InvestAssistantDto.AnalysisResponse>> getAnalysis(
            @RequestParam("market") @Pattern(regexp = "KR|US", message = "market must be KR or US") String market,
            @RequestParam("symbol") @NotBlank String symbol) {
        return ResponseEntity.ok(new SingleResponseDto<>(investAssistantService.analyze(market, symbol)));
    }

    @GetMapping("/analysis/v2")
    public ResponseEntity<SingleResponseDto<InvestAssistantV2Dto.AnalysisResponse>> getAnalysisV2(
            @RequestParam("market") @Pattern(regexp = "KR|US", message = "market must be KR or US") String market,
            @RequestParam("symbol") @NotBlank String symbol,
            @RequestParam(name = "compare_symbols", required = false) List<String> compareSymbols) {
        return ResponseEntity.ok(new SingleResponseDto<>(
                investAssistantV2Service.analyze(market, symbol, compareSymbols)));
    }

    @GetMapping("/analysis/v3")
    public ResponseEntity<SingleResponseDto<InvestAssistantV3Dto.AnalysisResponse>> getAnalysisV3(
            @RequestParam("market") @Pattern(regexp = "KR|US", message = "market must be KR or US") String market,
            @RequestParam("symbol") @NotBlank String symbol,
            @RequestParam(name = "compare_symbols", required = false) List<String> compareSymbols) {
        return ResponseEntity.ok(new SingleResponseDto<>(
                investAssistantV3Service.analyze(market, symbol, compareSymbols)));
    }

    @GetMapping("/chart")
    public ResponseEntity<SingleResponseDto<InvestChartDto.ChartResponse>> getChart(
            @RequestParam("market") @Pattern(regexp = "KR|US", message = "market must be KR or US") String market,
            @RequestParam("symbol") @NotBlank String symbol,
            @RequestParam(name = "interval", required = false) String interval) {
        return ResponseEntity.ok(new SingleResponseDto<>(
                investChartService.getChart(market, symbol, interval)));
    }

    @GetMapping("/symbols/suggest")
    public ResponseEntity<SingleResponseDto<InvestAssistantDto.SymbolSuggestResponse>> suggestSymbols(
            @RequestParam("market") @Pattern(regexp = "KR|US", message = "market must be KR or US") String market,
            @RequestParam("query") @NotBlank String query,
            @RequestParam(name = "limit", required = false) Integer limit) {
        return ResponseEntity.ok(new SingleResponseDto<>(
                investSymbolSearchService.suggest(market, query, limit)));
    }
}
