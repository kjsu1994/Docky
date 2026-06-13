package community.auth.filter;

import community.auth.jwt.JwtTokenizer;
import community.auth.session.AuthSessionService;
import community.auth.utils.ErrorResponder;
import community.auth.utils.CustomAuthorityUtils;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.security.SignatureException;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.ObjectUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;

public class JwtVerificationFilter extends OncePerRequestFilter {
    private final JwtTokenizer jwtTokenizer;
    private final CustomAuthorityUtils customAuthorityUtils;

    private final RedisTemplate<String, String> redisTemplate;
    private final MemberRepository memberRepository;

    public JwtVerificationFilter(JwtTokenizer jwtTokenizer,
                                 CustomAuthorityUtils customAuthorityUtils,
                                 RedisTemplate<String, String> redisTemplate,
                                 MemberRepository memberRepository) {

        this.jwtTokenizer = jwtTokenizer;
        this.customAuthorityUtils = customAuthorityUtils;
        this.redisTemplate = redisTemplate;
        this.memberRepository = memberRepository;
    }
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) throws ServletException {
        return !StringUtils.hasText(resolveBearerToken(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            String jws = resolveBearerToken(request);
            String encodeBase64SecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());
            Jws<Claims> claims = jwtTokenizer.getClaims(jws, encodeBase64SecretKey);

//            isExpired(claims);

            if (!setAuthenticationToContext(request, response, jws, claims.getBody())) {
                return;
            }
        } catch (SignatureException signatureException) {
            request.setAttribute("exception", signatureException);
        } catch (ExpiredJwtException expiredJwtException) {
            request.setAttribute("exception", expiredJwtException);
        } catch (Exception e) {
            request.setAttribute("exception", e);
        }


        filterChain.doFilter(request, response);
    }

    private String resolveBearerToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (!StringUtils.hasText(authorization)
                || !authorization.regionMatches(true, 0, "Bearer ", 0, "Bearer ".length())) {
            return null;
        }
        return authorization.substring("Bearer ".length()).trim();
    }

    private void isExpired(Jws<Claims> claimsJws) {
        if (claimsJws.getBody().getExpiration().after(new Date())) {
            throw new ExpiredJwtException(claimsJws.getHeader(), claimsJws.getBody(), "토큰 기한 만료");
        }
    }

    private boolean setAuthenticationToContext(HttpServletRequest request,
                                               HttpServletResponse response,
                                               String jws,
                                               Claims claimsBody) throws IOException {
        String tokenFromRedis = redisTemplate.opsForValue().get(jws);

        if (ObjectUtils.isEmpty(tokenFromRedis)) {
            String username = (String) claimsBody.get("username");
            if (!StringUtils.hasText(username)) {
                return true;
            }
            Member member = memberRepository.findByEmail(username).orElse(null);
            if (member == null || member.getMemberStatus() == Member.MemberStatus.MEMBER_QUIT) {
                ErrorResponder.sendErrorResponse(response, ExceptionCode.NOT_VALIDATE);
                return false;
            }
            if (isIssuedBeforeInvalidation(claimsBody.getIssuedAt(), member.getCredentialsInvalidatedAt())) {
                ErrorResponder.sendErrorResponse(response, ExceptionCode.CREDENTIALS_EXPIRED);
                return false;
            }
            if (member.isPasswordResetRequired() && !isPasswordResetAllowedPath(request)) {
                ErrorResponder.sendErrorResponse(response, ExceptionCode.PASSWORD_RESET_REQUIRED);
                return false;
            }
            Object sessionId = claimsBody.get(AuthSessionService.SESSION_ID_CLAIM);
            if (sessionId instanceof String && StringUtils.hasText((String) sessionId)) {
                request.setAttribute(AuthSessionService.SESSION_ID_REQUEST_ATTRIBUTE, sessionId);
            }

            List<GrantedAuthority> authorities =
                    customAuthorityUtils.createAuthorities(extractRoleNames(claimsBody.get("roles")));

            Authentication authentication
                    = new UsernamePasswordAuthenticationToken(username, null, authorities);
            SecurityContextHolder.getContext().setAuthentication(authentication);
        }
        return true;
    }

    private boolean isPasswordResetAllowedPath(HttpServletRequest request) {
        String path = request.getRequestURI();
        String method = request.getMethod();
        return ("GET".equalsIgnoreCase(method) && "/members".equals(path))
                || ("POST".equalsIgnoreCase(method) && "/members/password/change-required".equals(path))
                || ("POST".equalsIgnoreCase(method) && "/members/logout".equals(path));
    }

    private boolean isIssuedBeforeInvalidation(Date issuedAt, LocalDateTime invalidatedAt) {
        if (issuedAt == null || invalidatedAt == null) {
            return false;
        }
        return issuedAt.toInstant().isBefore(invalidatedAt.atZone(ZoneId.systemDefault()).toInstant());
    }

    // JWT claim roles can come back as a raw List<?> from the parser, so validate and normalize first.
    // JWT roles claim 은 parser 이후 raw List<?> 형태일 수 있어 문자열 목록으로 안전하게 정규화한다.
    private List<String> extractRoleNames(Object rolesClaim) {
        if (!(rolesClaim instanceof List<?>)) {
            return List.of();
        }
        List<?> rawRoles = (List<?>) rolesClaim;
        return rawRoles.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .toList();
    }
}

