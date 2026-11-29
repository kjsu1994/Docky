package community.auth.oauth2;

import community.admin.sanction.service.AdminSanctionService;
import community.auth.jwt.JwtTokenizer;
import community.auth.refreshtoken.RefreshToken;
import community.auth.refreshtoken.RefreshTokenCookieService;
import community.auth.refreshtoken.RefreshTokenHasher;
import community.auth.refreshtoken.RefreshTokenRepository;
import community.auth.service.MemberAuthCacheService;
import community.auth.session.AuthSessionService;
import community.auth.support.OauthProfile;
import community.auth.support.OauthProfileExtractor;
import community.auth.utils.CustomAuthorityUtils;
import community.auth.utils.ErrorResponder;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.util.UriComponentsBuilder;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class Oauth2MemberSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {
    private final JwtTokenizer jwtTokenizer;
    private final CustomAuthorityUtils customAuthorityUtils;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AdminSanctionService adminSanctionService;
    private final RedisTemplate<String, String> redisTemplate;
    private final CookieOAuth2AuthorizationRequestRepository authorizationRequestRepository;
    private final RefreshTokenCookieService refreshTokenCookieService;
    private final AuthSessionService authSessionService;

    @Autowired(required = false)
    private MemberAuthCacheService memberAuthCacheService;

    public Oauth2MemberSuccessHandler(JwtTokenizer jwtTokenizer,
                                      CustomAuthorityUtils customAuthorityUtils,
                                      MemberRepository memberRepository,
                                      RefreshTokenRepository refreshTokenRepository,
                                      AdminSanctionService adminSanctionService,
                                      RedisTemplate<String, String> redisTemplate,
                                      CookieOAuth2AuthorizationRequestRepository authorizationRequestRepository,
                                      RefreshTokenCookieService refreshTokenCookieService,
                                      AuthSessionService authSessionService) {
        this.jwtTokenizer = jwtTokenizer;
        this.customAuthorityUtils = customAuthorityUtils;
        this.memberRepository = memberRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.adminSanctionService = adminSanctionService;
        this.redisTemplate = redisTemplate;
        this.authorizationRequestRepository = authorizationRequestRepository;
        this.refreshTokenCookieService = refreshTokenCookieService;
        this.authSessionService = authSessionService;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException, ServletException {
        OAuth2User oauth2User = (OAuth2User) authentication.getPrincipal();
        OauthProfile oauthProfile = OauthProfileExtractor.from(authentication, oauth2User);
        Member.AuthProvider authProvider = oauthProfile.getAuthProvider();
        String email = oauthProfile.getEmail();
        if (!StringUtils.hasText(email)) {
            ErrorResponder.sendErrorResponse(response, HttpStatus.UNAUTHORIZED);
            return;
        }
        customAuthorityUtils.createRoles(email);

        Optional<Member> optionalMember = memberRepository.findByEmail(email);
        Member member = optionalMember.orElseGet(() -> createOauthMember(oauthProfile));
        boolean memberChanged = syncOauthAccount(member, oauthProfile);
        if (member.getMemberStatus() == Member.MemberStatus.MEMBER_QUIT) {
            // OAuth 로그인 시 탈퇴 계정은 기존 이력을 보존한 채 재활성화한다.
            member.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
            member.setAuthProvider(authProvider);
            if (member.getRoles() == null || member.getRoles().isEmpty()) {
                member.setRoles(new ArrayList<>(customAuthorityUtils.createRoles(member.getEmail())));
            }
            memberChanged = true;
        }
        if (memberChanged) {
            member = memberRepository.save(member);
            if (memberAuthCacheService != null) {
                memberAuthCacheService.evict(member.getEmail());
            }
        }
        if (member.getRoles() != null && !member.getRoles().isEmpty() && "BAN".equals(member.getRoles().get(0))) {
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

        boolean remember = authorizationRequestRepository.resolveRemember(request);
        String sessionId = authSessionService.newSessionId();
        String accessToken = delegateAccessToken(member, sessionId);
        String refreshToken = delegateRefreshToken(member, remember, sessionId);
        int refreshExpirationMinutes = jwtTokenizer.getRefreshTokenExpirationMinutes(remember);
        redisTemplate.opsForValue().set(withdrawReauthKey(member.getMemberId()), "1", 5, TimeUnit.MINUTES);

        authSessionService.createSession(member, refreshToken, remember, refreshExpirationMinutes, request, sessionId);
        redisTemplate.opsForValue().set(
                member.getEmail(),
                refreshToken,
                refreshExpirationMinutes,
                TimeUnit.MINUTES
        );

        setTokenResponseHeaders(response);
        response.setHeader("Authorization", "Bearer " + accessToken);
        refreshTokenCookieService.addRefreshTokenCookie(request, response, refreshToken, TimeUnit.MINUTES.toSeconds(refreshExpirationMinutes));

        URI memberUri = memberCreateURI(request, accessToken);
        log.info("OAuth2 success redirect prepared. memberId={}", member.getMemberId());
        getRedirectStrategy().sendRedirect(request, response, memberUri.toString());
    }

    public String delegateAccessToken(Member member) {
        return delegateAccessToken(member, null);
    }

    public String delegateAccessToken(Member member, String sessionId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("username", member.getEmail());
        claims.put("roles", member.getRoles());
        if (StringUtils.hasText(sessionId)) {
            claims.put(AuthSessionService.SESSION_ID_CLAIM, sessionId);
        }

        String subject = member.getEmail();
        Date expiration = jwtTokenizer.getTokenExpiration(jwtTokenizer.getAccessTokenExpirationMinutes());
        String base64EncodedSecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());
        return jwtTokenizer.generateAccessToken(claims, subject, expiration, base64EncodedSecretKey);
    }

    public String delegateRefreshToken(Member member) {
        return delegateRefreshToken(member, true);
    }

    public String delegateRefreshToken(Member member, boolean remember) {
        return delegateRefreshToken(member, remember, null);
    }

    public String delegateRefreshToken(Member member, boolean remember, String sessionId) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("typ", "refresh");
        claims.put("remember", remember);
        if (StringUtils.hasText(sessionId)) {
            claims.put(AuthSessionService.SESSION_ID_CLAIM, sessionId);
        }

        String subject = member.getEmail();
        Date expiration = jwtTokenizer.getTokenExpiration(jwtTokenizer.getRefreshTokenExpirationMinutes(remember));
        String base64EncodedSecretKey = jwtTokenizer.encodeBase64SecretKey(jwtTokenizer.getSecretKey());
        return jwtTokenizer.generateRefreshToken(claims, subject, expiration, base64EncodedSecretKey);
    }

    private URI memberCreateURI(HttpServletRequest request, String accessToken) {
        MultiValueMap<String, String> queryParams = new LinkedMultiValueMap<>();
        queryParams.add("accessToken", accessToken);
        // 레거시 프론트 access token 파싱 호환성을 위해 snake_case 파라미터도 함께 전달한다.
        queryParams.add("access_token", accessToken);

        String tokenFragment = UriComponentsBuilder.newInstance()
                .queryParams(queryParams)
                .build()
                .toUriString()
                .replaceFirst("^\\?", "");

        // 프록시와 도메인 차이를 줄이기 위해 same-origin 경로로 고정한다.
        return UriComponentsBuilder.fromPath("/login")
                .fragment(tokenFragment)
                .build()
                .toUri();
    }

    private void setTokenResponseHeaders(HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("Pragma", "no-cache");
    }

    private Member createOauthMember(OauthProfile oauthProfile) {
        // Create a member from the OAuth profile on first login.
        String email = oauthProfile.getEmail();
        Member member = new Member();
        member.setEmail(email);
        member.setName(oauthProfile.resolveDisplayName());
        member.setPhone(oauthProfile.getPhone());
        member.setAuthProvider(oauthProfile.getAuthProvider());
        member.setProfileUrl(oauthProfile.getProfileUrl());
        member.setPassword(getPasswordEncoder().encode(UUID.randomUUID().toString()));
        member.setRoles(new ArrayList<>(customAuthorityUtils.createRoles(email)));
        member.setPoint(10000);

        Level level = new Level();
        level.setMember(member);
        level.setUserName(member.getName());
        member.setLevel(level);

        return memberRepository.save(member);
    }

    private boolean syncOauthAccount(Member member, OauthProfile oauthProfile) {
        boolean changed = false;
        Member.AuthProvider authProvider = oauthProfile.getAuthProvider();
        if (member.getAuthProvider() != authProvider) {
            member.setAuthProvider(authProvider);
            changed = true;
        }
        String profileUrl = oauthProfile.getProfileUrl();
        if (!StringUtils.hasText(member.getProfileUrl()) && StringUtils.hasText(profileUrl)) {
            member.setProfileUrl(profileUrl);
            changed = true;
        }
        String name = oauthProfile.resolveDisplayName();
        if (shouldFillName(member.getName(), member.getEmail()) && StringUtils.hasText(name)) {
            member.setName(name);
            if (member.getLevel() != null) {
                member.getLevel().setUserName(name);
            }
            changed = true;
        }
        if (!StringUtils.hasText(member.getPhone()) && StringUtils.hasText(oauthProfile.getPhone())) {
            member.setPhone(oauthProfile.getPhone());
            changed = true;
        }
        return changed;
    }

    private boolean shouldFillName(String currentName, String email) {
        if (!StringUtils.hasText(currentName)) {
            return true;
        }
        if ("oauth-user".equals(currentName)) {
            return true;
        }
        return StringUtils.hasText(email)
                && email.contains("@")
                && currentName.equals(email.substring(0, email.indexOf('@')));
    }

    private PasswordEncoder getPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private String withdrawReauthKey(long memberId) {
        return "withdraw:reauth:" + memberId;
    }
}
