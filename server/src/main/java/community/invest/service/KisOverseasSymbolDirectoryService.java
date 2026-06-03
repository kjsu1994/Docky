package community.invest.service;

import community.common.io.BoundedInputStream;
import community.invest.dto.InvestAssistantDto;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.net.URL;
import java.net.URLConnection;
import java.nio.charset.Charset;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Slf4j
@Service
public class KisOverseasSymbolDirectoryService {

    private static final Charset KIS_MASTER_CHARSET = Charset.forName("MS949");
    private static final Duration CACHE_TTL = Duration.ofHours(12);
    private static final int MASTER_CONNECT_TIMEOUT_MS = 3000;
    private static final int MASTER_READ_TIMEOUT_MS = 5000;
    private static final int MASTER_ZIP_MAX_BYTES = 8 * 1024 * 1024;
    private static final int MASTER_ZIP_MAX_ENTRIES = 8;
    private static final int MASTER_MAX_LINES = 200_000;
    private static final int MASTER_MAX_LINE_CHARS = 4096;
    private static final List<UsMarketFile> US_MARKET_FILES = List.of(
            new UsMarketFile("nas", "NAS", "NASDAQ"),
            new UsMarketFile("nys", "NYS", "NYSE"),
            new UsMarketFile("ams", "AMS", "AMEX")
    );

    private volatile CachedDirectory cachedDirectory;

    public List<InvestAssistantDto.SymbolCandidate> searchUs(String query, int limit) {
        if (!StringUtils.hasText(query)) {
            return List.of();
        }

        String normalizedQuery = query.trim().toUpperCase(Locale.ROOT);
        String rawQuery = query.trim();
        List<ScoredEntry> matches = new ArrayList<>();

        for (UsSymbolInfo entry : getDirectory().values()) {
            BigDecimal score = score(entry, normalizedQuery, rawQuery);
            if (score == null) {
                continue;
            }
            matches.add(new ScoredEntry(entry, score));
        }

        matches.sort(Comparator
                .comparing(ScoredEntry::getScore, Comparator.reverseOrder())
                .thenComparing(item -> item.getEntry().getSymbol()));

        List<InvestAssistantDto.SymbolCandidate> items = new ArrayList<>();
        for (ScoredEntry match : matches) {
            items.add(toCandidate(match.getEntry(), match.getScore()));
            if (items.size() >= limit) {
                break;
            }
        }
        return items;
    }

    public Optional<InvestAssistantDto.SymbolCandidate> findUsBySymbol(String symbol) {
        if (!StringUtils.hasText(symbol)) {
            return Optional.empty();
        }
        UsSymbolInfo entry = getDirectory().get(symbol.trim().toUpperCase(Locale.ROOT));
        return entry == null ? Optional.empty() : Optional.of(toCandidate(entry, BigDecimal.ONE));
    }

    private Map<String, UsSymbolInfo> getDirectory() {
        CachedDirectory snapshot = cachedDirectory;
        if (snapshot != null && Instant.now().isBefore(snapshot.expiresAt)) {
            return snapshot.entries;
        }
        synchronized (this) {
            snapshot = cachedDirectory;
            if (snapshot != null && Instant.now().isBefore(snapshot.expiresAt)) {
                return snapshot.entries;
            }

            Map<String, UsSymbolInfo> loaded = loadUsDirectory();
            cachedDirectory = new CachedDirectory(loaded, Instant.now().plus(CACHE_TTL));
            return loaded;
        }
    }

    private Map<String, UsSymbolInfo> loadUsDirectory() {
        Map<String, UsSymbolInfo> entries = new LinkedHashMap<>();
        for (UsMarketFile marketFile : US_MARKET_FILES) {
            try {
                loadMarketFile(entries, marketFile);
            } catch (Exception ex) {
                log.warn("KIS overseas symbol master load failed. marketPrefix={}", marketFile.prefix, ex);
            }
        }
        return entries;
    }

    private void loadMarketFile(Map<String, UsSymbolInfo> entries, UsMarketFile marketFile) throws IOException {
        String url = String.format(Locale.ROOT,
                "https://new.real.download.dws.co.kr/common/master/%smst.cod.zip",
                marketFile.prefix);

        try (InputStream inputStream = openMasterStream(url);
             ZipInputStream zipInputStream = new ZipInputStream(inputStream)) {

            ZipEntry entry;
            int entryCount = 0;
            int lineCount = 0;
            while ((entry = zipInputStream.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MASTER_ZIP_MAX_ENTRIES) {
                    throw new IOException("KIS overseas master ZIP entry limit exceeded");
                }
                if (entry.isDirectory()) {
                    continue;
                }
                BufferedReader reader = new BufferedReader(new InputStreamReader(zipInputStream, KIS_MASTER_CHARSET));
                String line;
                while ((line = readBoundedLine(reader)) != null) {
                    lineCount++;
                    if (lineCount > MASTER_MAX_LINES) {
                        throw new IOException("KIS overseas master line limit exceeded");
                    }
                    parseLine(entries, marketFile, line);
                }
                zipInputStream.closeEntry();
            }
        }
    }

    private InputStream openMasterStream(String url) throws IOException {
        URLConnection connection = new URL(url).openConnection();
        connection.setConnectTimeout(MASTER_CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(MASTER_READ_TIMEOUT_MS);
        long contentLength = connection.getContentLengthLong();
        if (contentLength > MASTER_ZIP_MAX_BYTES) {
            throw new IOException("KIS overseas master ZIP response exceeds allowed size");
        }
        return new BoundedInputStream(connection.getInputStream(), MASTER_ZIP_MAX_BYTES);
    }

    private String readBoundedLine(BufferedReader reader) throws IOException {
        StringBuilder line = new StringBuilder();
        int next;
        while ((next = reader.read()) != -1) {
            if (next == '\n') {
                break;
            }
            if (next == '\r') {
                continue;
            }
            if (line.length() >= MASTER_MAX_LINE_CHARS) {
                throw new IOException("KIS overseas master line length limit exceeded");
            }
            line.append((char) next);
        }
        if (next == -1 && line.length() == 0) {
            return null;
        }
        return line.toString();
    }

    private void parseLine(Map<String, UsSymbolInfo> entries, UsMarketFile marketFile, String line) {
        if (!StringUtils.hasText(line)) {
            return;
        }

        String[] columns = line.split("\t", -1);
        if (columns.length < 9) {
            return;
        }

        String symbol = clean(columns[4]);
        if (!StringUtils.hasText(symbol)) {
            return;
        }

        String koreanName = columns.length > 6 ? clean(columns[6]) : null;
        String englishName = columns.length > 7 ? clean(columns[7]) : null;
        String securityType = columns.length > 8 ? clean(columns[8]) : null;
        String currency = columns.length > 9 ? clean(columns[9]) : "USD";

        entries.put(symbol.toUpperCase(Locale.ROOT), UsSymbolInfo.builder()
                .symbol(symbol.toUpperCase(Locale.ROOT))
                .companyName(StringUtils.hasText(englishName) ? englishName : koreanName)
                .koreanName(koreanName)
                .englishName(englishName)
                .exchange(marketFile.exchangeName)
                .exchangeCode(marketFile.exchangeCode)
                .assetType(resolveAssetType(securityType))
                .currency(StringUtils.hasText(currency) ? currency : "USD")
                .build());
    }

    private BigDecimal score(UsSymbolInfo entry, String normalizedQuery, String rawQuery) {
        if (entry.getSymbol().equals(normalizedQuery)) {
            return BigDecimal.ONE;
        }
        if (entry.getSymbol().startsWith(normalizedQuery)) {
            return BigDecimal.valueOf(0.98);
        }

        String englishName = upper(entry.getEnglishName());
        if (StringUtils.hasText(englishName)) {
            if (englishName.startsWith(normalizedQuery)) {
                return BigDecimal.valueOf(0.95);
            }
            if (englishName.contains(normalizedQuery)) {
                return BigDecimal.valueOf(0.9);
            }
        }

        String koreanName = entry.getKoreanName();
        if (StringUtils.hasText(koreanName)) {
            if (koreanName.startsWith(rawQuery)) {
                return BigDecimal.valueOf(0.92);
            }
            if (koreanName.contains(rawQuery)) {
                return BigDecimal.valueOf(0.88);
            }
        }

        return null;
    }

    private InvestAssistantDto.SymbolCandidate toCandidate(UsSymbolInfo entry, BigDecimal score) {
        String companyName = StringUtils.hasText(entry.getCompanyName()) ? entry.getCompanyName() : entry.getSymbol();
        return InvestAssistantDto.SymbolCandidate.builder()
                .symbol(entry.getSymbol())
                .companyName(companyName)
                .displayName(companyName + "(" + entry.getSymbol() + ")")
                .exchange(entry.getExchange())
                .assetType(entry.getAssetType())
                .currency(entry.getCurrency())
                .region("UNITED_STATES")
                .matchScore(score)
                .build();
    }

    private String resolveAssetType(String securityType) {
        if ("3".equals(securityType)) {
            return "ETF";
        }
        if ("1".equals(securityType)) {
            return "INDEX";
        }
        if ("4".equals(securityType)) {
            return "WARRANT";
        }
        return "EQUITY";
    }

    private String clean(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private String upper(String value) {
        return value == null ? null : value.toUpperCase(Locale.ROOT);
    }

    @AllArgsConstructor
    private static class CachedDirectory {
        private final Map<String, UsSymbolInfo> entries;
        private final Instant expiresAt;
    }

    @Getter
    @Builder
    private static class UsSymbolInfo {
        private String symbol;
        private String companyName;
        private String koreanName;
        private String englishName;
        private String exchange;
        private String exchangeCode;
        private String assetType;
        private String currency;
    }

    @Getter
    @AllArgsConstructor
    private static class ScoredEntry {
        private final UsSymbolInfo entry;
        private final BigDecimal score;
    }

    @AllArgsConstructor
    private static class UsMarketFile {
        private final String prefix;
        private final String exchangeCode;
        private final String exchangeName;
    }
}
