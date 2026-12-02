package community.common.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.servlet.ServletException;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class HttpOperationalLoggingFilterTest {

    @Test
    void resolvesClientIpForFailedOperationalRequest() throws Exception {
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        HttpOperationalLoggingFilter filter = new HttpOperationalLoggingFilter(clientIpResolver);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/audits");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(500);

        filter.doFilter(request, response, (servletRequest, servletResponse) -> {
        });

        verify(clientIpResolver).resolve(request);
    }

    @Test
    void doesNotResolveClientIpForSkippedActuatorMetricsRequest() throws Exception {
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        HttpOperationalLoggingFilter filter = new HttpOperationalLoggingFilter(clientIpResolver);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/prometheus");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(500);

        filter.doFilter(request, response, (servletRequest, servletResponse) -> {
        });

        org.mockito.Mockito.verifyNoInteractions(clientIpResolver);
    }

    @Test
    void logsAndRethrowsRequestFailure() {
        ClientIpResolver clientIpResolver = mock(ClientIpResolver.class);
        HttpOperationalLoggingFilter filter = new HttpOperationalLoggingFilter(clientIpResolver);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/admin/audits");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertThatThrownBy(() -> filter.doFilter(request, response, (servletRequest, servletResponse) -> {
            throw new ServletException("failure");
        })).isInstanceOf(ServletException.class);

        verify(clientIpResolver).resolve(request);
    }
}
