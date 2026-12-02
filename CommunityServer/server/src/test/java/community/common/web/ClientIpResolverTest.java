package community.common.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpResolverTest {

    private final ClientIpResolver resolver = new ClientIpResolver();

    @Test
    void resolvePrefersCloudflareConnectingIp() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("CF-Connecting-IP", "203.0.113.11");
        request.addHeader("X-Forwarded-For", "198.51.100.10, 10.0.0.5");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.11");
    }

    @Test
    void resolveSkipsUnknownForwardedValues() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("CF-Connecting-IP", "unknown");
        request.addHeader("X-Forwarded-For", "unknown, 198.51.100.12, 10.0.0.8");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.12");
    }

    @Test
    void resolveParsesForwardedHeaderForValue() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Forwarded", "for=\"198.51.100.24:443\";proto=https");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.24");
    }

    @Test
    void resolveFallsBackToRemoteAddress() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.15");

        assertThat(resolver.resolve(request)).isEqualTo("10.0.0.15");
    }

    @Test
    void resolveRejectsVeryLongInvalidProxyHeaderToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "203.0.113." + "1".repeat(200));
        request.setRemoteAddr("10.0.0.22");

        assertThat(resolver.resolve(request)).isEqualTo("10.0.0.22");
    }

    @Test
    void resolveRemovesControlCharactersFromProxyHeaderToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Real-IP", "203.0.113.7\u0000\u001F");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.7");
    }

    @Test
    void resolveRejectsNonIpProxyHeaderAndFallsBackToRemoteAddress() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("CF-Connecting-IP", "attacker-controlled");
        request.addHeader("X-Forwarded-For", "_hidden");
        request.setRemoteAddr("10.0.0.21");

        assertThat(resolver.resolve(request)).isEqualTo("10.0.0.21");
    }

    @Test
    void resolveAcceptsIpv6ProxyHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "2001:db8::1");

        assertThat(resolver.resolve(request)).isEqualTo("2001:db8::1");
    }
}
