package community.invest.service;

import community.exception.BusinessLogicException;
import community.invest.dto.InvestAssistantDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class InvestSymbolSearchService {

    private static final int DEFAULT_LIMIT = 5;
    private static final int MAX_LIMIT = 10;

    private final KisDomesticSymbolDirectoryService kisDomesticSymbolDirectoryService;
    private final KisOverseasSymbolDirectoryService kisOverseasSymbolDirectoryService;
    private final DartCompanyDirectoryService dartCompanyDirectoryService;

    public InvestAssistantDto.SymbolSuggestResponse suggest(String marketValue, String query, Integer limitValue) {
        InvestMarket market = InvestMarket.from(marketValue);
        int limit = sanitizeLimit(limitValue);
        String normalizedQuery = query == null ? "" : query.trim();
        String searchKeyword = normalizeUsSearchKeyword(normalizedQuery);

        List<InvestAssistantDto.SymbolCandidate> items = market == InvestMarket.KR
                ? searchKr(normalizedQuery, limit)
                : searchUs(normalizedQuery, searchKeyword, limit);

        return InvestAssistantDto.SymbolSuggestResponse.builder()
                .market(market.name())
                .query(normalizedQuery)
                .items(items)
                .build();
    }

    private List<InvestAssistantDto.SymbolCandidate> searchUs(String rawQuery, String searchKeyword, int limit) {
        List<InvestAssistantDto.SymbolCandidate> kisItems = kisOverseasSymbolDirectoryService.searchUs(rawQuery, limit);
        if (kisItems.isEmpty() && !rawQuery.equalsIgnoreCase(searchKeyword)) {
            kisItems = kisOverseasSymbolDirectoryService.searchUs(searchKeyword, limit);
        }
        if (!kisItems.isEmpty()) {
            return kisItems;
        }
        return buildUsTickerFallback(rawQuery, searchKeyword);
    }

    private List<InvestAssistantDto.SymbolCandidate> searchKr(String query, int limit) {
        List<InvestAssistantDto.SymbolCandidate> kisItems = kisDomesticSymbolDirectoryService.search(query, limit);
        if (!kisItems.isEmpty()) {
            return kisItems;
        }
        return searchKrDart(query, limit);
    }

    private List<InvestAssistantDto.SymbolCandidate> searchKrDart(String query, int limit) {
        try {
            return dartCompanyDirectoryService.search(query, limit).stream()
                    .map(company -> toKrDartCandidate(company, query))
                    .toList();
        } catch (BusinessLogicException ex) {
            return List.of();
        }
    }

    private InvestAssistantDto.SymbolCandidate toKrDartCandidate(
            DartCompanyDirectoryService.DartCompany company,
            String query) {
        return InvestAssistantDto.SymbolCandidate.builder()
                .symbol(company.getStockCode())
                .companyName(company.getCorpName())
                .displayName(company.getCorpName() + "(" + company.getStockCode() + ")")
                .exchange("KRX")
                .assetType("EQUITY")
                .currency("KRW")
                .region("KOREA")
                .matchScore(scoreDartCandidate(company, query))
                .build();
    }

    private BigDecimal scoreDartCandidate(DartCompanyDirectoryService.DartCompany company, String query) {
        int priority = dartCompanyDirectoryService.resolveSearchPriority(company, query);
        if (priority == 0) return BigDecimal.valueOf(0.96);
        if (priority == 1) return BigDecimal.valueOf(0.92);
        if (priority == 2) return BigDecimal.valueOf(0.9);
        if (priority == 3) return BigDecimal.valueOf(0.86);
        return BigDecimal.valueOf(0.78);
    }

    private List<InvestAssistantDto.SymbolCandidate> buildUsTickerFallback(String rawQuery, String searchKeyword) {
        if (!looksLikeTicker(searchKeyword)) {
            return List.of();
        }

        String symbol = searchKeyword.trim().toUpperCase(Locale.ROOT);
        Optional<InvestAssistantDto.SymbolCandidate> kisCandidate = kisOverseasSymbolDirectoryService.findUsBySymbol(symbol);
        if (kisCandidate.isPresent()) {
            return List.of(kisCandidate.get());
        }

        String companyName = extractCompanyName(rawQuery);
        return List.of(InvestAssistantDto.SymbolCandidate.builder()
                .symbol(symbol)
                .companyName(companyName)
                .displayName(companyName + "(" + symbol + ")")
                .exchange("US")
                .assetType("EQUITY")
                .currency("USD")
                .region("UNITED_STATES")
                .matchScore(BigDecimal.ONE)
                .build());
    }

    private boolean looksLikeTicker(String query) {
        if (!StringUtils.hasText(query)) {
            return false;
        }
        String trimmed = query.trim();
        return trimmed.length() <= 8 && trimmed.matches("[A-Za-z][A-Za-z0-9._-]*");
    }

    private String normalizeUsSearchKeyword(String query) {
        if (!StringUtils.hasText(query)) {
            return query;
        }
        String trimmed = query.trim();
        int openIndex = trimmed.lastIndexOf('(');
        int closeIndex = trimmed.lastIndexOf(')');
        if (openIndex >= 0 && closeIndex > openIndex) {
            String candidate = trimmed.substring(openIndex + 1, closeIndex).trim();
            if (looksLikeTicker(candidate)) {
                return candidate.toUpperCase(Locale.ROOT);
            }
        }
        return trimmed;
    }

    private String extractCompanyName(String rawQuery) {
        if (!StringUtils.hasText(rawQuery)) {
            return "";
        }
        String trimmed = rawQuery.trim();
        int openIndex = trimmed.lastIndexOf('(');
        if (openIndex > 0) {
            String companyName = trimmed.substring(0, openIndex).trim();
            if (StringUtils.hasText(companyName)) {
                return companyName;
            }
        }
        return normalizeUsSearchKeyword(trimmed);
    }

    private int sanitizeLimit(Integer limitValue) {
        if (limitValue == null) {
            return DEFAULT_LIMIT;
        }
        return Math.max(1, Math.min(MAX_LIMIT, limitValue));
    }
}
