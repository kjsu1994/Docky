package community.auth.oauth2;

import community.admin.sanction.service.AdminSanctionService;
import community.auth.jwt.JwtTokenizer;
import community.auth.refreshtoken.RefreshToken;
import community.auth.refreshtoken.RefreshTokenRepository;
import community.auth.utils.CustomAuthorityUtils;
import community.auth.utils.ErrorResponder;
import community.exception.BusinessLogicException;
import community.exception.ExceptionCode;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.*;

@Slf4j
@Component
public class Oauth2MemberSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {
    private final JwtTokenizer jwtTokenizer;
    private final CustomAuthorityUtils customAuthorityUtils;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AdminSanctionService adminSanctionService;

    public Oauth2MemberSuccessHandler(JwtTokenizer jwtTokenizer,
                                      CustomAuthorityUtils customAuthorityUtils,
                                      MemberRepository memberRepository,
                                      RefreshTokenRepository refreshTokenRepository,
                                      AdminSanctionService adminSanctionService) {
        this.jwtTokenizer = jwtTokenizer;
        this.customAuthorityUtils = customAuthorityUtils;
        this.memberRepository = memberRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.adminSanctionService = adminSanctionService;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException, ServletException {
        OAuth2User oauth2User = (OAuth2User) authentication.getPrincipal();
        String email = String.valueOf(oauth2User.getAttributes().get("email"));
        customAuthorityUtils.createRoles(email);

        Optional<Member> optionalMember = memberRepository.findByEmail(email);
        if (optionalMember.isEmpty()) {
            throw new BusinessLogicException(ExceptionCode.MEMBER_NOT_FOUND);
        }

        Member member = optionalMember.get();
        if (!member.getRoles().isEmpty() && "BAN".equals(member.getRoles().get(0))) {
            ErrorResponder.sendErrorResponse(response, HttpStatus.FORBIDDEN);
            return;
        }

        if (adminSanctionService.isMemberSanctionActive(member.getMemberId())) {
            ErrorResponder.sendAccountLockedResponse(
                    response,
                    adminSanctionService.getActiveSanctionInfoByMemberId(member.getMemberId()).orElse(null)
            );
            return;
        }

        String accessToken = delegateAccessToken(member);
        String refreshToken = delegateRefreshToken(member);

        RefreshToken savedRefreshToken = new RefreshToken();
        savedRefreshToken.setRefreshToken(refreshToken);
        refreshTokenRepository.save(savedRefreshToken);

        response.setHeader("Authorization", "Bearer " + accessToken);
        response.setHeader("RefreshToken", refreshToken);

        URI memberUri = memberCreateURI(request, accessToken, refreshToken);
        getRedirectStrategy().sendRedirect(request, response, memberUri.toString());
    }

    public String delegateAccessToken(Member member) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("username", member.getEmail());
        claims.put("roles", member.getRoles());

        String subject = member.getEmail();
        Date expiration = jwtTokenizer.getTokenExpiration(jwtTokenizer.getAccessTokenExpirationMinutes());
        String base64EncodedSecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());
        return jwtTokenizer.generateAccessToken(claims, subject, expiration, base64EncodedSecretKey);
    }

    public String delegateRefreshToken(Member member) {
        String subject = member.getEmail();
        Date expiration = jwtTokenizer.getTokenExpiration(jwtTokenizer.getRefreshTokenExpirationMinutes());
        String base64EncodedSecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());
        return jwtTokenizer.generateRefreshToken(subject, expiration, base64EncodedSecretKey);
    }

    private URI memberCreateURI(HttpServletRequest request, String accessToken, String refreshToken) {
        MultiValueMap<String, String> queryParams = new LinkedMultiValueMap<>();
        queryParams.add("accessToken", accessToken);
        queryParams.add("refreshToken", refreshToken);
        // 호환성 유지/for compatibility with older frontend parsing.
        queryParams.add("access_token", accessToken);
        queryParams.add("refresh_token", refreshToken);

        String forwardedProto = request.getHeader("X-Forwarded-Proto");
        String forwardedHost = request.getHeader("X-Forwarded-Host");
        String forwardedPort = request.getHeader("X-Forwarded-Port");

        String scheme = (forwardedProto != null && !forwardedProto.isBlank()) ? forwardedProto : request.getScheme();
        String hostPort = (forwardedHost != null && !forwardedHost.isBlank()) ? forwardedHost : request.getServerName();

        String host = hostPort;
        Integer port = null;
        if (hostPort.contains(":")) {
            String[] split = hostPort.split(":", 2);
            host = split[0];
            try {
                port = Integer.parseInt(split[1]);
            } catch (NumberFormatException ignore) {
                port = null;
            }
        } else if (forwardedPort != null && !forwardedPort.isBlank()) {
            try {
                int parsedPort = Integer.parseInt(forwardedPort);
                if (!(("http".equalsIgnoreCase(scheme) && parsedPort == 80)
                        || ("https".equalsIgnoreCase(scheme) && parsedPort == 443))) {
                    port = parsedPort;
                }
            } catch (NumberFormatException ignore) {
                port = null;
            }
        }

        UriComponentsBuilder builder = UriComponentsBuilder
                .newInstance()
                .scheme(scheme)
                .host(host)
                .path("/login")
                .queryParams(queryParams);

        if (port != null) {
            builder.port(port);
        }

        return builder.build().toUri();
    }
}
