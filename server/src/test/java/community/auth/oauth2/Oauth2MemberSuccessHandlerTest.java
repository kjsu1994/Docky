package community.auth.oauth2;

import community.admin.sanction.service.AdminSanctionService;
import community.auth.jwt.JwtTokenizer;
import community.auth.refreshtoken.RefreshToken;
import community.auth.refreshtoken.RefreshTokenCookieService;
import community.auth.refreshtoken.RefreshTokenRepository;
import community.auth.session.AuthSessionService;
import community.auth.utils.CustomAuthorityUtils;
import community.member.entity.Member;
import community.member.repository.MemberRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class Oauth2MemberSuccessHandlerTest {

    @Test
    @DisplayName("탈퇴 계정의 OAuth2 로그인은 ACCOUNT_DISABLED 대신 MEMBER_ACTIVE 복구 처리한다")
    @SuppressWarnings("unchecked")
    void withdrawnOauthMemberShouldBeReactivatedOnSuccess() throws Exception {
        JwtTokenizer jwtTokenizer = mock(JwtTokenizer.class);
        CustomAuthorityUtils authorityUtils = mock(CustomAuthorityUtils.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
        AdminSanctionService sanctionService = mock(AdminSanctionService.class);
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        CookieOAuth2AuthorizationRequestRepository authorizationRequestRepository = new CookieOAuth2AuthorizationRequestRepository();
        AuthSessionService authSessionService = mock(AuthSessionService.class);
        when(authSessionService.newSessionId()).thenReturn("test-session-id");

        Oauth2MemberSuccessHandler handler = new Oauth2MemberSuccessHandler(
                jwtTokenizer, authorityUtils, memberRepository, refreshTokenRepository, sanctionService, redisTemplate,
                authorizationRequestRepository, new RefreshTokenCookieService(), authSessionService
        );

        String email = "oauth-reactivate@test.com";
        Member withdrawn = new Member();
        withdrawn.setMemberId(7L);
        withdrawn.setEmail(email);
        withdrawn.setMemberStatus(Member.MemberStatus.MEMBER_QUIT);
        withdrawn.setRoles(new ArrayList<>());
        withdrawn.setAuthProvider(Member.AuthProvider.LOCAL);

        when(authorityUtils.createRoles(anyString())).thenReturn(new ArrayList<>(Arrays.asList("ROLE_USER")));
        when(memberRepository.findByEmail(email)).thenReturn(Optional.of(withdrawn));
        when(memberRepository.save(any(Member.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(sanctionService.isMemberSanctionActive(7L)).thenReturn(false);
        when(jwtTokenizer.getAccessTokenExpirationMinutes()).thenReturn(60);
        when(jwtTokenizer.getRefreshTokenExpirationMinutes(anyBoolean())).thenReturn(120);
        when(jwtTokenizer.getTokenExpiration(any(Integer.class))).thenReturn(new Date(System.currentTimeMillis() + 60000));
        when(jwtTokenizer.encodeBase64SecretKey(anyString())).thenReturn("encoded-secret");
        when(jwtTokenizer.getSecretKey()).thenReturn("secret");
        when(jwtTokenizer.generateAccessToken(org.mockito.ArgumentMatchers.<Map<String, Object>>any(), anyString(), any(Date.class), anyString())).thenReturn("access-token");
        when(jwtTokenizer.generateRefreshToken(anyMap(), anyString(), any(Date.class), anyString())).thenReturn("refresh-token");
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(invocation -> invocation.getArgument(0));

        OAuth2User oAuth2User = mock(OAuth2User.class);
        Map<String, Object> attrs = new HashMap<>();
        attrs.put("email", email);
        attrs.put("name", "oauth-user");
        when(oAuth2User.getAttributes()).thenReturn(attrs);

        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(oAuth2User);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/google");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, authentication);

        assertThat(withdrawn.getMemberStatus()).isEqualTo(Member.MemberStatus.MEMBER_ACTIVE);
        assertThat(withdrawn.getAuthProvider()).isEqualTo(Member.AuthProvider.GOOGLE);
        assertThat(withdrawn.getRoles()).contains("ROLE_USER");
        assertThat(response.getStatus()).isEqualTo(302);
        assertThat(response.getHeader("Authorization")).startsWith("Bearer ");
        assertThat(response.getHeader("RefreshToken")).isNull();
        assertThat(response.getHeaders("Set-Cookie")).anySatisfy(cookie ->
                assertThat(cookie).contains(RefreshTokenCookieService.REFRESH_TOKEN_COOKIE_NAME + "=refresh-token")
                        .contains("HttpOnly"));
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(response.getRedirectedUrl()).startsWith("/login#");
        assertThat(response.getRedirectedUrl()).contains("accessToken=access-token");
        assertThat(response.getRedirectedUrl()).doesNotContain("refreshToken=");
        assertThat(response.getRedirectedUrl()).doesNotContain("refresh_token=");
        assertThat(response.getRedirectedUrl()).doesNotContain("/login?");
        verify(memberRepository).save(withdrawn);
    }

    @Test
    @DisplayName("Naver OAuth success reactivates withdrawn member with provider and profile image")
    @SuppressWarnings("unchecked")
    void withdrawnNaverOauthMemberShouldKeepNaverProviderAndProfileImage() throws Exception {
        JwtTokenizer jwtTokenizer = mock(JwtTokenizer.class);
        CustomAuthorityUtils authorityUtils = mock(CustomAuthorityUtils.class);
        MemberRepository memberRepository = mock(MemberRepository.class);
        RefreshTokenRepository refreshTokenRepository = mock(RefreshTokenRepository.class);
        AdminSanctionService sanctionService = mock(AdminSanctionService.class);
        RedisTemplate<String, String> redisTemplate = mock(RedisTemplate.class);
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        CookieOAuth2AuthorizationRequestRepository authorizationRequestRepository = new CookieOAuth2AuthorizationRequestRepository();
        AuthSessionService authSessionService = mock(AuthSessionService.class);
        when(authSessionService.newSessionId()).thenReturn("test-session-id");

        Oauth2MemberSuccessHandler handler = new Oauth2MemberSuccessHandler(
                jwtTokenizer, authorityUtils, memberRepository, refreshTokenRepository, sanctionService, redisTemplate,
                authorizationRequestRepository, new RefreshTokenCookieService(), authSessionService
        );

        String email = "naver-reactivate@test.com";
        String profileUrl = "https://ssl.pstatic.net/profile.jpg";
        Member withdrawn = new Member();
        withdrawn.setMemberId(8L);
        withdrawn.setEmail(email);
        withdrawn.setMemberStatus(Member.MemberStatus.MEMBER_QUIT);
        withdrawn.setRoles(new ArrayList<>());
        withdrawn.setAuthProvider(Member.AuthProvider.LOCAL);

        when(authorityUtils.createRoles(anyString())).thenReturn(new ArrayList<>(Arrays.asList("ROLE_USER")));
        when(memberRepository.findByEmail(email)).thenReturn(Optional.of(withdrawn));
        when(memberRepository.save(any(Member.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(sanctionService.isMemberSanctionActive(8L)).thenReturn(false);
        when(jwtTokenizer.getAccessTokenExpirationMinutes()).thenReturn(60);
        when(jwtTokenizer.getRefreshTokenExpirationMinutes(anyBoolean())).thenReturn(120);
        when(jwtTokenizer.getTokenExpiration(any(Integer.class))).thenReturn(new Date(System.currentTimeMillis() + 60000));
        when(jwtTokenizer.encodeBase64SecretKey(anyString())).thenReturn("encoded-secret");
        when(jwtTokenizer.getSecretKey()).thenReturn("secret");
        when(jwtTokenizer.generateAccessToken(org.mockito.ArgumentMatchers.<Map<String, Object>>any(), anyString(), any(Date.class), anyString())).thenReturn("access-token");
        when(jwtTokenizer.generateRefreshToken(anyMap(), anyString(), any(Date.class), anyString())).thenReturn("refresh-token");
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Map<String, Object> responseAttrs = new HashMap<>();
        responseAttrs.put("email", email);
        responseAttrs.put("name", "naver-user");
        responseAttrs.put("mobile", "01012345678");
        responseAttrs.put("profile_image", profileUrl);
        Map<String, Object> attrs = new HashMap<>();
        attrs.put("response", responseAttrs);
        OAuth2User oAuth2User = new DefaultOAuth2User(
                Collections.singleton(new SimpleGrantedAuthority("ROLE_USER")),
                attrs,
                "response"
        );
        Authentication authentication = new OAuth2AuthenticationToken(
                oAuth2User,
                oAuth2User.getAuthorities(),
                "naver"
        );

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/login/oauth2/code/naver");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, authentication);

        assertThat(withdrawn.getMemberStatus()).isEqualTo(Member.MemberStatus.MEMBER_ACTIVE);
        assertThat(withdrawn.getAuthProvider()).isEqualTo(Member.AuthProvider.NAVER);
        assertThat(withdrawn.getName()).isEqualTo("naver-user");
        assertThat(withdrawn.getPhone()).isEqualTo("010-1234-5678");
        assertThat(withdrawn.getProfileUrl()).isEqualTo(profileUrl);
        assertThat(withdrawn.getRoles()).contains("ROLE_USER");
        assertThat(response.getStatus()).isEqualTo(302);
        verify(memberRepository).save(withdrawn);
    }
}
