package community.common.http;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.web.client.RestTemplate;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;

public final class ExternalApiResponseReader {

    private static final int BUFFER_SIZE = 8 * 1024;

    private ExternalApiResponseReader() {
    }

    public static String getForUtf8(RestTemplate restTemplate, String url, HttpHeaders headers, int maxBytes) {
        return getForUtf8(restTemplate, URI.create(url), headers, maxBytes);
    }

    public static String getForUtf8(RestTemplate restTemplate, URI uri, HttpHeaders headers, int maxBytes) {
        return executeForUtf8(restTemplate, uri, HttpMethod.GET, headers, null, maxBytes);
    }

    public static byte[] getForBytes(RestTemplate restTemplate, String url, HttpHeaders headers, int maxBytes) {
        return getForBytes(restTemplate, URI.create(url), headers, maxBytes);
    }

    public static byte[] getForBytes(RestTemplate restTemplate, URI uri, HttpHeaders headers, int maxBytes) {
        return executeForBytes(restTemplate, uri, HttpMethod.GET, headers, null, maxBytes);
    }

    public static String postJsonForUtf8(RestTemplate restTemplate, String url, HttpHeaders headers, String jsonBody, int maxBytes) {
        return postJsonForUtf8(restTemplate, URI.create(url), headers, jsonBody, maxBytes);
    }

    public static String postJsonForUtf8(RestTemplate restTemplate, URI uri, HttpHeaders headers, String jsonBody, int maxBytes) {
        return executeForUtf8(restTemplate, uri, HttpMethod.POST, headers, jsonBody, maxBytes);
    }

    private static String executeForUtf8(RestTemplate restTemplate, URI uri, HttpMethod method,
                                         HttpHeaders headers, String requestBody, int maxBytes) {
        byte[] bytes = executeForBytes(restTemplate, uri, method, headers, requestBody, maxBytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static byte[] executeForBytes(RestTemplate restTemplate, URI uri, HttpMethod method,
                                          HttpHeaders headers, String requestBody, int maxBytes) {
        if (maxBytes <= 0) {
            throw new IllegalArgumentException("maxBytes must be positive");
        }
        byte[] requestBytes = requestBody == null ? new byte[0] : requestBody.getBytes(StandardCharsets.UTF_8);
        return restTemplate.execute(
                uri,
                method,
                request -> {
                    if (headers != null) {
                        request.getHeaders().putAll(headers);
                    }
                    if (requestBytes.length > 0) {
                        request.getBody().write(requestBytes);
                    }
                },
                response -> {
                    long contentLength = response.getHeaders().getContentLength();
                    if (contentLength > maxBytes) {
                        throw tooLarge(maxBytes);
                    }
                    return readBytes(response.getBody(), maxBytes);
                }
        );
    }

    private static byte[] readBytes(InputStream inputStream, int maxBytes) throws IOException {
        if (inputStream == null) {
            return new byte[0];
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream(Math.min(maxBytes, BUFFER_SIZE));
        byte[] buffer = new byte[BUFFER_SIZE];
        int totalBytes = 0;
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            totalBytes += read;
            if (totalBytes > maxBytes) {
                throw tooLarge(maxBytes);
            }
            outputStream.write(buffer, 0, read);
        }
        return outputStream.toByteArray();
    }

    private static IllegalStateException tooLarge(int maxBytes) {
        return new IllegalStateException("External API response body exceeds " + maxBytes + " bytes");
    }
}
