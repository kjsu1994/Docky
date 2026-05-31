package community.auth.oauth2;

import community.admin.sanction.service.AdminSanctionService;
import community.auth.jwt.JwtTokenizer;
import community.auth.refreshtoken.RefreshToken;
import community.auth.refreshtoken.RefreshTokenRepository;
import community.auth.utils.CustomAuthorityUtils;
import community.auth.utils.ErrorResponder;
import community.member.entity.Level;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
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

    public Oauth2MemberSuccessHandler(JwtTokenizer jwtTokenizer,
                                      CustomAuthorityUtils customAuthorityUtils,
                                      MemberRepository memberRepository,
                                      RefreshTokenRepository refreshTokenRepository,
                                      AdminSanctionService adminSanctionService,
                                      RedisTemplate<String, String> redisTemplate) {
        this.jwtTokenizer = jwtTokenizer;
        this.customAuthorityUtils = customAuthorityUtils;
        this.memberRepository = memberRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.adminSanctionService = adminSanctionService;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response, Authentication authentication)
            throws IOException, ServletException {
        OAuth2User oauth2User = (OAuth2User) authentication.getPrincipal();
        String email = String.valueOf(oauth2User.getAttributes().get("email"));
        customAuthorityUtils.createRoles(email);

        Optional<Member> optionalMember = memberRepository.findByEmail(email);
        Member member = optionalMember.orElseGet(() -> createOauthMember(oauth2User, email));
        if (member.getMemberStatus() == Member.MemberStatus.MEMBER_QUIT) {
            // OAuth 로그인 시 탈퇴 계정은 기존 이력을 보존한 채 재활성화한다.
            member.setMemberStatus(Member.MemberStatus.MEMBER_ACTIVE);
            member.setAuthProvider(Member.AuthProvider.GOOGLE);
            if (member.getRoles() == null || member.getRoles().isEmpty()) {
                member.setRoles(new ArrayList<>(customAuthorityUtils.createRoles(member.getEmail())));
            }
            member = memberRepository.save(member);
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

        String accessToken = delegateAccessToken(member);
        String refreshToken = delegateRefreshToken(member);
        redisTemplate.opsForValue().set(withdrawReauthKey(member.getMemberId()), "1", 5, TimeUnit.MINUTES);

        RefreshToken savedRefreshToken = new RefreshToken();
        savedRefreshToken.setRefreshToken(refreshToken);
        refreshTokenRepository.save(savedRefreshToken);

        response.setHeader("Authorization", "Bearer " + accessToken);
        response.setHeader("RefreshToken", refreshToken);

        URI memberUri = memberCreateURI(request, accessToken, refreshToken);
        log.info("OAuth2 success redirect prepared. email={}, redirectPath={}", email, memberUri);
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
        // 레거시 프론트 토큰 파싱 호환성을 위해 snake_case 파라미터도 함께 전달한다.
        queryParams.add("access_token", accessToken);
        queryParams.add("refresh_token", refreshToken);

        // 프록시와 도메인 차이를 줄이기 위해 same-origin 경로로 고정한다.
        return UriComponentsBuilder.fromPath("/login")
                .queryParams(queryParams)
                .build()
                .toUri();
    }

    private Member createOauthMember(OAuth2User oauth2User, String email) {
        // 최초 Google OAuth 로그인 사용자를 자동 생성한다.
        Object nameAttr = oauth2User.getAttributes().get("name");
        String defaultName = email != null && email.contains("@") ? email.substring(0, email.indexOf('@')) : "google-user";
        Member member = new Member();
        member.setEmail(email);
        member.setName(nameAttr != null && !String.valueOf(nameAttr).isBlank() ? String.valueOf(nameAttr) : defaultName);
        member.setAuthProvider(Member.AuthProvider.GOOGLE);
        member.setPassword(getPasswordEncoder().encode(UUID.randomUUID().toString()));
        member.setRoles(new ArrayList<>(customAuthorityUtils.createRoles(email)));
        member.setPoint(10000);

        Level level = new Level();
        level.setMember(member);
        level.setUserName(member.getName());
        member.setLevel(level);

        return memberRepository.save(member);
    }

    private PasswordEncoder getPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private String withdrawReauthKey(long memberId) {
        return "withdraw:reauth:" + memberId;
    }
}
