package community.common.http;

import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.impl.conn.PoolingHttpClientConnectionManager;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.util.concurrent.TimeUnit;

public final class ExternalApiRestTemplateFactory {

    private static final int MAX_TOTAL_CONNECTIONS = 100;
    private static final int MAX_CONNECTIONS_PER_ROUTE = 20;
    private static final long IDLE_CONNECTION_EVICT_SECONDS = 30L;

    // 외부 API 호출마다 TCP/TLS 핸드셰이크를 반복하지 않도록 공유 커넥션 풀을 사용한다.
    private static final CloseableHttpClient SHARED_HTTP_CLIENT = createPooledHttpClient();

    private ExternalApiRestTemplateFactory() {
    }

    private static CloseableHttpClient createPooledHttpClient() {
        PoolingHttpClientConnectionManager connectionManager = new PoolingHttpClientConnectionManager();
        connectionManager.setMaxTotal(MAX_TOTAL_CONNECTIONS);
        connectionManager.setDefaultMaxPerRoute(MAX_CONNECTIONS_PER_ROUTE);
        return HttpClients.custom()
                .setConnectionManager(connectionManager)
                .evictExpiredConnections()
                .evictIdleConnections(IDLE_CONNECTION_EVICT_SECONDS, TimeUnit.SECONDS)
                .disableCookieManagement()
                .build();
    }

    public static RestTemplate create(int connectTimeoutMs, int readTimeoutMs) {
        HttpComponentsClientHttpRequestFactory factory = new HttpComponentsClientHttpRequestFactory(SHARED_HTTP_CLIENT);
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setConnectionRequestTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        return new RestTemplate(factory);
    }
}
