package community.auth.mfa;

import community.auth.utils.ErrorResponder;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

@RequiredArgsConstructor
public class AdminMfaFilter extends OncePerRequestFilter {
    private final AdminMfaService adminMfaService;
    private final MemberRepository memberRepository;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        return !requiresAdminStepUp(path);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !isAdmin(authentication)) {
            filterChain.doFilter(request, response);
            return;
        }
        String email = authentication.getName();
        Member member = StringUtils.hasText(email) ? memberRepository.findByEmail(email).orElse(null) : null;
        if (member == null || !adminMfaService.isAdmin(member)) {
            filterChain.doFilter(request, response);
            return;
        }
        if (!adminMfaService.isVerified(request)) {
            ErrorResponder.sendErrorResponse(response, ExceptionCode.ADMIN_MFA_REQUIRED);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean requiresAdminStepUp(String path) {
        return path != null
                && (path.equals("/admin")
                || path.startsWith("/admin/")
                || path.equals("/actuator/prometheus")
                || path.equals("/actuator/metrics")
                || path.startsWith("/actuator/metrics/"));
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(role -> "ROLE_ADMIN".equals(role) || "ROLE_MASTER".equals(role));
    }
}
