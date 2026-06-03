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
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Slf4j
@Service
public class KisDomesticSymbolDirectoryService {

    private static final Charset KIS_MASTER_CHARSET = Charset.forName("MS949");
    private static final Duration CACHE_TTL = Duration.ofHours(12);
    private static final int MASTER_CONNECT_TIMEOUT_MS = 3000;
    private static final int MASTER_READ_TIMEOUT_MS = 5000;
    private static final int MASTER_ZIP_MAX_BYTES = 8 * 1024 * 1024;
    private static final int MASTER_ZIP_MAX_ENTRIES = 8;
    private static final int MASTER_MAX_LINES = 200_000;
    private static final int MASTER_MAX_LINE_CHARS = 4096;
    private static final int FIXED_TAIL_LENGTH = 228;
    private static final List<String> ETF_ETN_NAME_PREFIXES = Arrays.asList(
            "ACE", "ARIRANG", "HANARO", "KBSTAR", "KODEX", "KOSEF", "PLUS",
            "RISE", "SOL", "TIMEFOLIO", "TIGER", "TREX", "1Q",
            "마이티", "TRUE", "QV");
    private static final List<KrMarketFile> KR_MARKET_FILES = List.of(
            new KrMarketFile("kospi_code", "KOSPI"),
            new KrMarketFile("kosdaq_code", "KOSDAQ"),
            new KrMarketFile("konex_code", "KONEX")
    );
    private static final Map<String, KrSymbolInfo> FALLBACK_ENTRIES = buildFallbackEntries();

    private volatile CachedDirectory cachedDirectory;

    public List<InvestAssistantDto.SymbolCandidate> search(String query, int limit) {
        if (!StringUtils.hasText(query)) {
            return List.of();
        }

        String normalizedQuery = normalize(query);
        List<InvestAssistantDto.SymbolCandidate> fallbackItems = searchEntries(FALLBACK_ENTRIES, normalizedQuery, limit);
        if (!fallbackItems.isEmpty()) {
            return fallbackItems;
        }

        return searchEntries(getDirectory(), normalizedQuery, limit);
    }

    private List<InvestAssistantDto.SymbolCandidate> searchEntries(
            Map<String, KrSymbolInfo> entries,
            String normalizedQuery,
            int limit) {
        List<ScoredEntry> matches = new ArrayList<>();

        for (KrSymbolInfo entry : entries.values()) {
            BigDecimal score = score(entry, normalizedQuery);
            if (score == null) {
                continue;
            }
            matches.add(new ScoredEntry(entry, score));
        }

        matches.sort(Comparator
                .comparing(ScoredEntry::getScore, Comparator.reverseOrder())
                .thenComparing(item -> item.getEntry().getCompanyName(), Comparator.nullsLast(String::compareTo))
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

    public Optional<InvestAssistantDto.SymbolCandidate> findBySymbol(String symbol) {
        if (!StringUtils.hasText(symbol)) {
            return Optional.empty();
        }
        String normalizedSymbol = symbol.trim();
        KrSymbolInfo entry = FALLBACK_ENTRIES.get(normalizedSymbol);
        if (entry == null) {
            entry = getDirectory().get(normalizedSymbol);
        }
        return entry == null ? Optional.empty() : Optional.of(toCandidate(entry, BigDecimal.ONE));
    }

    private Map<String, KrSymbolInfo> getDirectory() {
        CachedDirectory snapshot = cachedDirectory;
        if (snapshot != null && Instant.now().isBefore(snapshot.expiresAt)) {
            return snapshot.entries;
        }
        synchronized (this) {
            snapshot = cachedDirectory;
            if (snapshot != null && Instant.now().isBefore(snapshot.expiresAt)) {
                return snapshot.entries;
            }

            Map<String, KrSymbolInfo> loaded = loadDirectory();
            cachedDirectory = new CachedDirectory(loaded, Instant.now().plus(CACHE_TTL));
            return loaded;
        }
    }

    private Map<String, KrSymbolInfo> loadDirectory() {
        Map<String, KrSymbolInfo> entries = new LinkedHashMap<>(FALLBACK_ENTRIES);
        for (KrMarketFile marketFile : KR_MARKET_FILES) {
            try {
                loadMarketFile(entries, marketFile);
            } catch (Exception ex) {
                log.warn("KIS domestic symbol master load failed. fileName={}", marketFile.fileName, ex);
            }
        }
        return entries;
    }

    private void loadMarketFile(Map<String, KrSymbolInfo> entries, KrMarketFile marketFile) throws IOException {
        String url = String.format(Locale.ROOT,
                "https://new.real.download.dws.co.kr/common/master/%s.mst.zip",
                marketFile.fileName);

        try (InputStream inputStream = openMasterStream(url);
             ZipInputStream zipInputStream = new ZipInputStream(inputStream)) {

            ZipEntry entry;
            int entryCount = 0;
            int lineCount = 0;
            while ((entry = zipInputStream.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MASTER_ZIP_MAX_ENTRIES) {
                    throw new IOException("KIS domestic master ZIP entry limit exceeded");
                }
                if (entry.isDirectory()) {
                    continue;
                }
                BufferedReader reader = new BufferedReader(new InputStreamReader(zipInputStream, KIS_MASTER_CHARSET));
                String line;
                while ((line = readBoundedLine(reader)) != null) {
                    lineCount++;
                    if (lineCount > MASTER_MAX_LINES) {
                        throw new IOException("KIS domestic master line limit exceeded");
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
            throw new IOException("KIS domestic master ZIP response exceeds allowed size");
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
                throw new IOException("KIS domestic master line length limit exceeded");
            }
            line.append((char) next);
        }
        if (next == -1 && line.length() == 0) {
            return null;
        }
        return line.toString();
    }

    private void parseLine(Map<String, KrSymbolInfo> entries, KrMarketFile marketFile, String line) {
        if (!StringUtils.hasText(line) || line.length() <= FIXED_TAIL_LENGTH) {
            return;
        }

        String prefix = line.substring(0, line.length() - FIXED_TAIL_LENGTH);
        String symbol = slice(prefix, 0, 9);
        if (!StringUtils.hasText(symbol)) {
            return;
        }

        String standardCode = slice(prefix, 9, 21);
        String companyName = trim(prefix.substring(Math.min(21, prefix.length())));
        if (!StringUtils.hasText(companyName)) {
            return;
        }

        entries.put(symbol, KrSymbolInfo.builder()
                .symbol(symbol)
                .standardCode(standardCode)
                .companyName(companyName)
                .exchange(marketFile.exchange)
                .assetType(classifyAssetType(companyName))
                .currency("KRW")
                .build());
    }

    private BigDecimal score(KrSymbolInfo entry, String normalizedQuery) {
        String symbol = entry.getSymbol();
        String normalizedName = normalize(entry.getCompanyName());

        if (symbol.equals(normalizedQuery)) {
            return BigDecimal.ONE;
        }
        if (symbol.startsWith(normalizedQuery)) {
            return BigDecimal.valueOf(0.98);
        }
        if (normalizedName.equals(normalizedQuery)) {
            return BigDecimal.valueOf(0.95);
        }
        if (normalizedName.startsWith(normalizedQuery)) {
            return BigDecimal.valueOf(0.9);
        }
        if (normalizedName.contains(normalizedQuery)) {
            return BigDecimal.valueOf(0.84);
        }
        return null;
    }

    private InvestAssistantDto.SymbolCandidate toCandidate(KrSymbolInfo entry, BigDecimal score) {
        return InvestAssistantDto.SymbolCandidate.builder()
                .symbol(entry.getSymbol())
                .companyName(entry.getCompanyName())
                .displayName(entry.getCompanyName() + "(" + entry.getSymbol() + ")")
                .exchange(entry.getExchange())
                .assetType(entry.getAssetType())
                .currency(entry.getCurrency())
                .region("KOREA")
                .matchScore(score)
                .build();
    }

    String classifyAssetType(String companyName) {
        String normalized = normalize(companyName);
        if (normalized.contains("ETF") || normalized.contains("ETN")) {
            return "ETF";
        }
        // KR ETF/ETN names often omit literal ETF/ETN tokens and start with issuer brand labels.
        // 국내 ETF/ETN 종목명은 ETF 문자열 없이 브랜드 접두어로 시작하는 경우가 많아 이를 함께 분류한다.
        for (String prefix : ETF_ETN_NAME_PREFIXES) {
            if (normalized.startsWith(normalize(prefix))) {
                return "ETF";
            }
        }
        if (normalized.contains("REIT")) {
            return "REIT";
        }
        return "EQUITY";
    }

    private String normalize(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        return value.replaceAll("\\s+", "").trim().toUpperCase(Locale.ROOT);
    }

    private String slice(String source, int startInclusive, int endExclusive) {
        if (source.length() <= startInclusive) {
            return null;
        }
        return trim(source.substring(startInclusive, Math.min(endExclusive, source.length())));
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static Map<String, KrSymbolInfo> buildFallbackEntries() {
        Map<String, KrSymbolInfo> entries = new LinkedHashMap<>();
        addFallback(entries, "005930", "삼성전자", "KOSPI", "EQUITY");
        addFallback(entries, "005935", "삼성전자우", "KOSPI", "EQUITY");
        addFallback(entries, "000660", "SK하이닉스", "KOSPI", "EQUITY");
        addFallback(entries, "373220", "LG에너지솔루션", "KOSPI", "EQUITY");
        addFallback(entries, "207940", "삼성바이오로직스", "KOSPI", "EQUITY");
        addFallback(entries, "005380", "현대차", "KOSPI", "EQUITY");
        addFallback(entries, "000270", "기아", "KOSPI", "EQUITY");
        addFallback(entries, "068270", "셀트리온", "KOSPI", "EQUITY");
        addFallback(entries, "035420", "NAVER", "KOSPI", "EQUITY");
        addFallback(entries, "035720", "카카오", "KOSPI", "EQUITY");
        addFallback(entries, "005490", "POSCO홀딩스", "KOSPI", "EQUITY");
        addFallback(entries, "051910", "LG화학", "KOSPI", "EQUITY");
        addFallback(entries, "006400", "삼성SDI", "KOSPI", "EQUITY");
        addFallback(entries, "028260", "삼성물산", "KOSPI", "EQUITY");
        addFallback(entries, "012330", "현대모비스", "KOSPI", "EQUITY");
        addFallback(entries, "086790", "하나금융지주", "KOSPI", "EQUITY");
        addFallback(entries, "105560", "KB금융", "KOSPI", "EQUITY");
        addFallback(entries, "055550", "신한지주", "KOSPI", "EQUITY");
        addFallback(entries, "042660", "한화오션", "KOSPI", "EQUITY");
        addFallback(entries, "012450", "한화에어로스페이스", "KOSPI", "EQUITY");
        addFallback(entries, "034020", "두산에너빌리티", "KOSPI", "EQUITY");
        addFallback(entries, "069500", "KODEX 200", "KOSPI", "ETF");
        addFallback(entries, "360750", "TIGER 미국S&P500", "KOSPI", "ETF");
        addFallback(entries, "229200", "KODEX 코스닥150", "KOSPI", "ETF");
        return Map.copyOf(entries);
    }

    private static void addFallback(
            Map<String, KrSymbolInfo> entries,
            String symbol,
            String companyName,
            String exchange,
            String assetType) {
        entries.put(symbol, KrSymbolInfo.builder()
                .symbol(symbol)
                .standardCode("")
                .companyName(companyName)
                .exchange(exchange)
                .assetType(assetType)
                .currency("KRW")
                .build());
    }

    @AllArgsConstructor
    private static class CachedDirectory {
        private final Map<String, KrSymbolInfo> entries;
        private final Instant expiresAt;
    }

    @Getter
    @Builder
    private static class KrSymbolInfo {
        private String symbol;
        private String standardCode;
        private String companyName;
        private String exchange;
        private String assetType;
        private String currency;
    }

    @Getter
    @AllArgsConstructor
    private static class ScoredEntry {
        private final KrSymbolInfo entry;
        private final BigDecimal score;
    }

    @AllArgsConstructor
    private static class KrMarketFile {
        private final String fileName;
        private final String exchange;
    }
}
