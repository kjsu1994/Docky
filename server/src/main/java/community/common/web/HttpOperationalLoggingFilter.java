package community.common.web;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class HttpOperationalLoggingFilter extends OncePerRequestFilter {
    static final long SLOW_REQUEST_THRESHOLD_MILLIS = 3_000L;

    private final ClientIpResolver clientIpResolver;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long startedNanos = System.nanoTime();
        Exception failure = null;
        try {
            filterChain.doFilter(request, response);
        } catch (IOException | ServletException | RuntimeException ex) {
            failure = ex;
            throw ex;
        } finally {
            logOperationalSignal(request, response, startedNanos, failure);
        }
    }

    private void logOperationalSignal(HttpServletRequest request,
                                      HttpServletResponse response,
                                      long startedNanos,
                                      Exception failure) {
        if (shouldSkip(request)) {
            return;
        }

        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedNanos);
        int status = response.getStatus();
        String method = request.getMethod();
        String path = request.getRequestURI();
        String requestId = MDC.get(RequestCorrelationFilter.MDC_REQUEST_ID_KEY);
        String clientIp = clientIpResolver.resolve(request);

        if (failure != null || status >= 500) {
            log.warn("HTTP request failed. method={}, path={}, status={}, durationMs={}, requestId={}, clientIp={}, errorType={}",
                    method,
                    path,
                    status,
                    durationMs,
                    requestId,
                    clientIp,
                    failure == null ? "response_status" : failure.getClass().getSimpleName());
            return;
        }

        if (durationMs >= SLOW_REQUEST_THRESHOLD_MILLIS) {
            log.warn("HTTP request slow. method={}, path={}, status={}, durationMs={}, requestId={}, clientIp={}",
                    method, path, status, durationMs, requestId, clientIp);
        }
    }

    private boolean shouldSkip(HttpServletRequest request) {
        String path = request == null ? "" : request.getRequestURI();
        return path.startsWith("/actuator/health")
                || path.startsWith("/actuator/prometheus")
                || path.startsWith("/actuator/metrics");
    }
}
