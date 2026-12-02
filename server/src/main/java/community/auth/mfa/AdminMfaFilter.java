package community.auth.mfa;

import community.auth.service.MemberAuthCacheService;
import community.auth.utils.ErrorResponder;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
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

public class AdminMfaFilter extends OncePerRequestFilter {
    private final AdminMfaService adminMfaService;
    private final MemberAuthCacheService memberAuthCacheService;
    private final MemberRepository fallbackMemberRepository;

    public AdminMfaFilter(AdminMfaService adminMfaService, MemberAuthCacheService memberAuthCacheService) {
        this.adminMfaService = adminMfaService;
        this.memberAuthCacheService = memberAuthCacheService;
        this.fallbackMemberRepository = null;
    }

    public AdminMfaFilter(AdminMfaService adminMfaService, MemberRepository memberRepository) {
        this.adminMfaService = adminMfaService;
        this.memberAuthCacheService = null;
        this.fallbackMemberRepository = memberRepository;
    }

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
        if (!isVerifiedAdminMember(request, authentication.getName())) {
            filterChain.doFilter(request, response);
            return;
        }
        if (!adminMfaService.isVerified(request)) {
            ErrorResponder.sendErrorResponse(response, ExceptionCode.ADMIN_MFA_REQUIRED);
            return;
        }
        filterChain.doFilter(request, response);
    }

    private boolean isVerifiedAdminMember(HttpServletRequest request, String email) {
        // JwtVerificationFilter가 이미 검증한 인증 스냅샷을 우선 재사용해 중복 DB 조회를 없앤다.
        Object cachedAttr = request.getAttribute(MemberAuthCacheService.REQUEST_ATTRIBUTE);
        if (cachedAttr instanceof MemberAuthCacheService.AuthMemberSnapshot) {
            return adminMfaService.isAdmin((MemberAuthCacheService.AuthMemberSnapshot) cachedAttr);
        }
        if (!StringUtils.hasText(email)) {
            return false;
        }
        if (memberAuthCacheService != null) {
            return memberAuthCacheService.findByEmail(email)
                    .map(adminMfaService::isAdmin)
                    .orElse(false);
        }
        Member member = fallbackMemberRepository != null ? fallbackMemberRepository.findByEmail(email).orElse(null) : null;
        return member != null && adminMfaService.isAdmin(member);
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
