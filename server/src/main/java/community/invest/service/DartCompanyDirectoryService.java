package community.invest.service;

import community.common.http.ExternalApiResponseReader;
import community.common.http.ExternalApiRestTemplateFactory;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.invest.config.InvestProperties;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Slf4j
@Service
@RequiredArgsConstructor
public class DartCompanyDirectoryService {

    private static final Map<String, List<String>> COMPANY_ALIASES = Map.of(
            "035420", List.of("네이버"),
            "035720", List.of("카카오"),
            "005380", List.of("현대차"),
            "012330", List.of("현대모비스"),
            "068270", List.of("셀트리온"),
            "000660", List.of("하이닉스", "에스케이하이닉스", "SK하이닉스")
    );
    private static final int CONNECT_TIMEOUT_MS = 2_000;
    private static final int READ_TIMEOUT_MS = 10_000;
    static final int MAX_CORP_CODE_ZIP_BYTES = 8 * 1024 * 1024;
    static final int MAX_CORP_CODE_XML_BYTES = 20 * 1024 * 1024;

    private final InvestProperties investProperties;
    private final RestTemplate restTemplate = ExternalApiRestTemplateFactory.create(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS);
    private final Map<String, DartCompany> stockCodeCache = new ConcurrentHashMap<>();

    public DartCompany getByStockCode(String stockCode) {
        validateApiKey();
        if (stockCodeCache.isEmpty()) {
            loadDirectory();
        }
        DartCompany company = stockCodeCache.get(stockCode);
        if (company == null) {
            throw new BusinessLogicException(ExceptionCode.INVEST_SYMBOL_NOT_FOUND,
                    "DART 고유번호를 찾을 수 없습니다. 종목코드: " + stockCode);
        }
        return company;
    }

    public List<DartCompany> search(String query, int limit) {
        validateApiKey();
        if (stockCodeCache.isEmpty()) {
            loadDirectory();
        }

        String normalized = normalize(query);
        if (!StringUtils.hasText(normalized)) {
            return List.of();
        }

        List<DartCompany> matches = new ArrayList<>();
        for (DartCompany company : stockCodeCache.values()) {
            String stockCode = normalize(company.getStockCode());
            if (stockCode.startsWith(normalized) || matchesCompanyName(company, normalized)) {
                matches.add(company);
            }
        }

        matches.sort(Comparator
                .comparing((DartCompany company) -> matchPriority(company, normalized))
                .thenComparing(DartCompany::getCorpName, Comparator.nullsLast(String::compareTo))
                .thenComparing(DartCompany::getStockCode, Comparator.nullsLast(String::compareTo)));

        return matches.size() > limit ? new ArrayList<>(matches.subList(0, limit)) : matches;
    }

    public int resolveSearchPriority(DartCompany company, String query) {
        return matchPriority(company, normalize(query));
    }

    private void validateApiKey() {
        if (!StringUtils.hasText(investProperties.getDart().getApiKey())) {
            throw new BusinessLogicException(ExceptionCode.INVEST_PROVIDER_NOT_CONFIGURED,
                    "DART API 키 설정이 필요합니다.");
        }
    }

    private synchronized void loadDirectory() {
        if (!stockCodeCache.isEmpty()) {
            return;
        }

        String uri = UriComponentsBuilder.fromHttpUrl(investProperties.getDart().getBaseUrl() + "/corpCode.xml")
                .queryParam("crtfc_key", investProperties.getDart().getApiKey())
                .build()
                .toUriString();

        byte[] responseBytes = ExternalApiResponseReader.getForBytes(restTemplate, uri, null, MAX_CORP_CODE_ZIP_BYTES);
        if (responseBytes == null || responseBytes.length == 0) {
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR, "DART 기업 고유번호 목록을 불러오지 못했습니다.");
        }

        try {
            byte[] xmlBytes = unzipSingleEntry(responseBytes);
            parseDirectory(xmlBytes);
            log.info("Loaded DART corp directory entries: {}", stockCodeCache.size());
        } catch (IOException ex) {
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "DART 기업 고유번호 압축 응답을 해제하지 못했습니다.");
        } catch (Exception ex) {
            throw new BusinessLogicException(ExceptionCode.UPSTREAM_API_ERROR,
                    "DART 기업 고유번호 목록을 해석하지 못했습니다.");
        }
    }

    private byte[] unzipSingleEntry(byte[] zipBytes) throws IOException {
        try (ZipInputStream zipInputStream = new ZipInputStream(new ByteArrayInputStream(zipBytes));
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            ZipEntry entry = zipInputStream.getNextEntry();
            if (entry == null) {
                throw new IOException("DART zip entry is missing");
            }

            byte[] buffer = new byte[4096];
            int totalBytes = 0;
            int read;
            while ((read = zipInputStream.read(buffer)) != -1) {
                totalBytes += read;
                if (totalBytes > MAX_CORP_CODE_XML_BYTES) {
                    throw new IOException("DART corp-code XML exceeds allowed size");
                }
                outputStream.write(buffer, 0, read);
            }
            return outputStream.toByteArray();
        }
    }

    private void parseDirectory(byte[] xmlBytes) throws Exception {
        Document document = secureDocumentBuilderFactory()
                .newDocumentBuilder()
                .parse(new ByteArrayInputStream(xmlBytes));

        NodeList listNodes = document.getElementsByTagName("list");
        for (int i = 0; i < listNodes.getLength(); i++) {
            org.w3c.dom.Node node = listNodes.item(i);
            NodeList children = node.getChildNodes();
            String corpCode = null;
            String corpName = null;
            String stockCode = null;

            for (int j = 0; j < children.getLength(); j++) {
                org.w3c.dom.Node child = children.item(j);
                String nodeName = child.getNodeName();
                String nodeValue = child.getTextContent();
                if ("corp_code".equals(nodeName)) {
                    corpCode = trim(nodeValue);
                } else if ("corp_name".equals(nodeName)) {
                    corpName = trim(nodeValue);
                } else if ("stock_code".equals(nodeName)) {
                    stockCode = trim(nodeValue);
                }
            }

            if (StringUtils.hasText(stockCode) && StringUtils.hasText(corpCode)) {
                stockCodeCache.put(stockCode, new DartCompany(corpCode, corpName, stockCode));
            }
        }
    }

    private DocumentBuilderFactory secureDocumentBuilderFactory() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        return factory;
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private boolean matchesCompanyName(DartCompany company, String normalizedQuery) {
        for (String candidate : companySearchTerms(company)) {
            if (candidate.contains(normalizedQuery)) {
                return true;
            }
        }
        return false;
    }

    private int matchPriority(DartCompany company, String normalizedQuery) {
        String stockCode = normalize(company.getStockCode());

        if (stockCode.equals(normalizedQuery)) {
            return 0;
        }
        if (stockCode.startsWith(normalizedQuery)) {
            return 1;
        }
        if (hasExactCompanyNameMatch(company, normalizedQuery)) {
            return 2;
        }
        if (hasPrefixCompanyNameMatch(company, normalizedQuery)) {
            return 3;
        }
        return 4;
    }

    private boolean hasExactCompanyNameMatch(DartCompany company, String normalizedQuery) {
        for (String candidate : companySearchTerms(company)) {
            if (candidate.equals(normalizedQuery)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasPrefixCompanyNameMatch(DartCompany company, String normalizedQuery) {
        for (String candidate : companySearchTerms(company)) {
            if (candidate.startsWith(normalizedQuery)) {
                return true;
            }
        }
        return false;
    }

    private Set<String> companySearchTerms(DartCompany company) {
        Set<String> terms = new LinkedHashSet<>();
        terms.add(normalize(company.getCorpName()));
        for (String alias : COMPANY_ALIASES.getOrDefault(company.getStockCode(), List.of())) {
            terms.add(normalize(alias));
        }
        return terms;
    }

    @Getter
    @AllArgsConstructor
    public static class DartCompany {
        private final String corpCode;
        private final String corpName;
        private final String stockCode;
    }
}
