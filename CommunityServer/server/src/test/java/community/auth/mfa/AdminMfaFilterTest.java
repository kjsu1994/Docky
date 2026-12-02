package community.auth.mfa;

import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.servlet.FilterChain;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminMfaFilterTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void actuatorPrometheusRequiresVerifiedAdminMfaSession() throws Exception {
        Fixture fixture = fixture(false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/prometheus");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        fixture.filter.doFilter(request, response, chain(chainCalled));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(chainCalled).isFalse();
    }

    @Test
    void actuatorMetricsAllowsVerifiedAdminMfaSession() throws Exception {
        Fixture fixture = fixture(true);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/metrics");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        fixture.filter.doFilter(request, response, chain(chainCalled));

        assertThat(chainCalled).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void adminWorkflowEndpointsRequireVerifiedAdminMfaSession() throws Exception {
        Fixture fixture = fixture(false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/anomalies/kpi");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        fixture.filter.doFilter(request, response, chain(chainCalled));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(chainCalled).isFalse();
    }

    @Test
    void adminWorkflowEndpointsAllowVerifiedAdminMfaSession() throws Exception {
        Fixture fixture = fixture(true);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin/anomalies/kpi");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        fixture.filter.doFilter(request, response, chain(chainCalled));

        assertThat(chainCalled).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    private Fixture fixture(boolean verified) {
        AdminMfaService adminMfaService = mock(AdminMfaService.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        Member admin = new Member();
        admin.setEmail("admin@example.com");
        admin.setRoles(List.of("ROLE_ADMIN", "ROLE_USER"));

        when(memberRepository.findByEmail("admin@example.com")).thenReturn(Optional.of(admin));
        when(adminMfaService.isAdmin(admin)).thenReturn(true);
        when(adminMfaService.isVerified(org.mockito.ArgumentMatchers.any())).thenReturn(verified);

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "admin@example.com",
                "n/a",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        ));

        return new Fixture(new AdminMfaFilter(adminMfaService, memberRepository));
    }

    private FilterChain chain(AtomicBoolean chainCalled) {
        return (request, response) -> chainCalled.set(true);
    }

    private static class Fixture {
        private final AdminMfaFilter filter;

        private Fixture(AdminMfaFilter filter) {
            this.filter = filter;
        }
    }
}
