package community.invest.service;

import community.invest.dto.InvestAssistantV2Dto;
import community.naver.dto.SearchNewsDto;
import community.naver.service.NaverClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.net.URI;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class KrInvestNewsService {

    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("<[^>]+>");
    private static final Pattern HTML_ENTITY_PATTERN = Pattern.compile("&[^;]+;");
    private static final Pattern URL_SCHEME_PATTERN = Pattern.compile("^[a-z][a-z0-9+.-]*:", Pattern.CASE_INSENSITIVE);
    private static final Pattern DOMAIN_LIKE_PATTERN = Pattern.compile("^[\\w-]+(\\.[\\w-]+)+(/|$|[?#])");
    private static final DateTimeFormatter NAVER_NEWS_DATE_FORMAT =
            DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z", Locale.ENGLISH);

    private final NaverClient naverClient;

    public List<InvestAssistantV2Dto.NewsIssue> getNewsIssues(String companyName) {
        if (!StringUtils.hasText(companyName)) {
            return List.of();
        }

        try {
            SearchNewsDto.Response response = naverClient.searchQuerySet(companyName, 1, 5, "date");
            if (response == null || response.getItems() == null) {
                return List.of();
            }

            List<InvestAssistantV2Dto.NewsIssue> issues = new ArrayList<>();
            for (SearchNewsDto.Response.NewsItem item : response.getItems()) {
                issues.add(InvestAssistantV2Dto.NewsIssue.builder()
                        .title(clean(item.getTitle()))
                        .source("NAVER_OPENAPI")
                        .publishedAt(parsePublishedAt(item.getPubDate()))
                        .summary(clean(item.getDescription()))
                        .url(safeNewsUrl(item))
                        .sentimentScore(null)
                        .sentimentLabel(null)
                        .relatedSymbols(List.of())
                        .build());
            }

            issues.sort(Comparator.comparing(InvestAssistantV2Dto.NewsIssue::getPublishedAt,
                    Comparator.nullsLast(Comparator.reverseOrder())));
            return issues;
        } catch (Exception ex) {
            log.warn("KR invest news lookup failed. companyName={}", companyName, ex);
            return List.of();
        }
    }

    private String clean(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String withoutTags = HTML_TAG_PATTERN.matcher(value).replaceAll("");
        String withoutEntities = HTML_ENTITY_PATTERN.matcher(withoutTags).replaceAll(" ");
        return withoutEntities.replaceAll("\\s+", " ").trim();
    }

    private String safeNewsUrl(SearchNewsDto.Response.NewsItem item) {
        if (item == null) {
            return null;
        }
        String originalUrl = normalizeExternalUrl(item.getOriginallink());
        if (StringUtils.hasText(originalUrl)) {
            return originalUrl;
        }
        return normalizeExternalUrl(item.getLink());
    }

    private String normalizeExternalUrl(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }

        String raw = value.trim();
        if (raw.startsWith("/") || raw.startsWith("#") || raw.startsWith("//")
                || raw.chars().anyMatch(Character::isISOControl)) {
            return null;
        }

        String compact = raw.replaceAll("[\\p{Cntrl}\\s]+", "").toLowerCase(Locale.ROOT);
        if (compact.startsWith("javascript:")
                || compact.startsWith("vbscript:")
                || compact.startsWith("data:")) {
            return null;
        }

        boolean hasScheme = URL_SCHEME_PATTERN.matcher(raw).find();
        if (!hasScheme) {
            if (!DOMAIN_LIKE_PATTERN.matcher(raw).find()) {
                return null;
            }
            raw = "https://" + raw;
        }

        try {
            URI uri = URI.create(raw);
            String scheme = uri.getScheme();
            if (!StringUtils.hasText(scheme)
                    || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))
                    || !StringUtils.hasText(uri.getHost())) {
                return null;
            }
            return uri.toString();
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String parsePublishedAt(String rawValue) {
        if (!StringUtils.hasText(rawValue)) {
            return null;
        }
        try {
            return ZonedDateTime.parse(rawValue, NAVER_NEWS_DATE_FORMAT).toOffsetDateTime().toString();
        } catch (Exception ex) {
            return rawValue;
        }
    }
}
