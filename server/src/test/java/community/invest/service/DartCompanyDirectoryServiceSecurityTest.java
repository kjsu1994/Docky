package community.invest.service;

import community.invest.config.InvestProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;
import org.xml.sax.SAXParseException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class DartCompanyDirectoryServiceSecurityTest {

    private final DartCompanyDirectoryService service = new DartCompanyDirectoryService(new InvestProperties());

    @Test
    void unzipSingleEntryRejectsOversizedInflatedXml() throws Exception {
        byte[] zipBytes = zipWithRepeatedBytes(DartCompanyDirectoryService.MAX_CORP_CODE_XML_BYTES + 1);
        Method method = DartCompanyDirectoryService.class.getDeclaredMethod("unzipSingleEntry", byte[].class);
        method.setAccessible(true);

        assertThatThrownBy(() -> method.invoke(service, (Object) zipBytes))
                .isInstanceOf(InvocationTargetException.class)
                .satisfies(ex -> assertThat(ex.getCause())
                        .isInstanceOf(IOException.class)
                        .hasMessageContaining("DART corp-code XML exceeds allowed size"));
    }

    @Test
    void parseDirectoryRejectsDoctypeDeclarations() throws Exception {
        byte[] xmlBytes = ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<!DOCTYPE result [\n"
                + "    <!ENTITY xxe SYSTEM \"file:///etc/passwd\">\n"
                + "]>\n"
                + "<result>\n"
                + "    <list>\n"
                + "        <corp_code>&xxe;</corp_code>\n"
                + "        <corp_name>테스트</corp_name>\n"
                + "        <stock_code>000001</stock_code>\n"
                + "    </list>\n"
                + "</result>\n").getBytes(StandardCharsets.UTF_8);
        Method method = DartCompanyDirectoryService.class.getDeclaredMethod("parseDirectory", byte[].class);
        method.setAccessible(true);

        assertThatThrownBy(() -> method.invoke(service, (Object) xmlBytes))
                .isInstanceOf(InvocationTargetException.class)
                .satisfies(ex -> assertThat(ex.getCause())
                        .isInstanceOf(SAXParseException.class)
                        .hasMessageContaining("DOCTYPE"));
    }

    @Test
    void loadDirectoryReadsCompressedZipThroughBoundedReader() {
        InvestProperties properties = new InvestProperties();
        properties.getDart().setApiKey("dart-key");
        properties.getDart().setBaseUrl("https://dart.example.test/api");
        DartCompanyDirectoryService boundedService = new DartCompanyDirectoryService(properties);
        RestTemplate restTemplate = (RestTemplate) ReflectionTestUtils.getField(boundedService, "restTemplate");
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();

        byte[] zipBytes = zipWithXml("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<result><list><corp_code>00126380</corp_code><corp_name>Test Corp</corp_name><stock_code>000001</stock_code></list></result>");
        server.expect(requestTo("https://dart.example.test/api/corpCode.xml?crtfc_key=dart-key"))
                .andRespond(withSuccess(zipBytes, MediaType.APPLICATION_OCTET_STREAM));

        DartCompanyDirectoryService.DartCompany company = boundedService.getByStockCode("000001");

        assertThat(company.getCorpCode()).isEqualTo("00126380");
        assertThat(company.getCorpName()).isEqualTo("Test Corp");
        server.verify();
    }

    @Test
    void companyDirectoryUsesBoundedZipResponseReaderContract() throws Exception {
        String source = Files.readString(Path.of("src/main/java/community/invest/service/DartCompanyDirectoryService.java"));

        assertThat(source)
                .contains("ExternalApiResponseReader.getForBytes")
                .contains("MAX_CORP_CODE_ZIP_BYTES")
                .contains("MAX_CORP_CODE_XML_BYTES")
                .doesNotContain("byte[].class")
                .doesNotContain("getForObject(");
    }

    private byte[] zipWithRepeatedBytes(int uncompressedBytes) throws IOException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        try (ZipOutputStream zipOutputStream = new ZipOutputStream(outputStream)) {
            zipOutputStream.putNextEntry(new ZipEntry("CORPCODE.xml"));
            byte[] chunk = "A".repeat(4096).getBytes(StandardCharsets.UTF_8);
            int remaining = uncompressedBytes;
            while (remaining > 0) {
                int writeSize = Math.min(chunk.length, remaining);
                zipOutputStream.write(chunk, 0, writeSize);
                remaining -= writeSize;
            }
            zipOutputStream.closeEntry();
        }
        return outputStream.toByteArray();
    }

    private byte[] zipWithXml(String xml) {
        try {
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            try (ZipOutputStream zipOutputStream = new ZipOutputStream(outputStream)) {
                zipOutputStream.putNextEntry(new ZipEntry("CORPCODE.xml"));
                zipOutputStream.write(xml.getBytes(StandardCharsets.UTF_8));
                zipOutputStream.closeEntry();
            }
            return outputStream.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
