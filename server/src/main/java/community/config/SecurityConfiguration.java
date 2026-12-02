package community.config;

import community.auth.filter.JwtAuthenticationFilter;
import community.auth.filter.JwtLogoutFilter;
import community.auth.filter.JwtVerificationFilter;
import community.auth.handler.MemberAccessDeniedHandler;
import community.auth.handler.MemberAuthenticationEntryPoint;
import community.auth.handler.MemberAuthenticationFailureHandler;
import community.auth.handler.MemberAuthenticationSuccessHandler;
import community.auth.handler.MemberLogoutHandler;
import community.auth.handler.MemberLogoutSuccessHandler;
import community.auth.jwt.JwtTokenizer;
import community.auth.login.LoginAttemptRateLimiter;
import community.auth.mfa.AdminMfaFilter;
import community.auth.mfa.AdminMfaService;
import community.auth.refreshtoken.RefreshTokenCookieService;
import community.auth.oauth2.CookieOAuth2AuthorizationRequestRepository;
import community.auth.oauth2.CustomOauth2UserService;
import community.auth.oauth2.Oauth2MemberSuccessHandler;
import community.auth.refreshtoken.RefreshTokenRepository;
import community.auth.service.MemberAuthCacheService;
import community.auth.session.AuthSessionService;
import community.auth.utils.CustomAuthorityUtils;
import community.stats.filter.VisitorTrackingFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;

import static org.springframework.security.config.Customizer.withDefaults;

@Configuration
@RequiredArgsConstructor
public class SecurityConfiguration {
    private static final String[] USER_ROLES = {"USER", "ADMIN", "MASTER"};
    private static final String[] ADMIN_ROLES = {"ADMIN", "MASTER"};

    private final JwtTokenizer jwtTokenizer;
    private final CustomAuthorityUtils authorityUtils;
    private final RedisTemplate<String, String> redisTemplate;
    private final CustomOauth2UserService customOauth2UserService;
    private final Oauth2MemberSuccessHandler oauth2MemberSuccessHandler;
    private final CookieOAuth2AuthorizationRequestRepository cookieOAuth2AuthorizationRequestRepository;
    private final MemberAuthenticationFailureHandler memberAuthenticationFailureHandler;
    private final LoginAttemptRateLimiter loginAttemptRateLimiter;
    private final MemberAuthCacheService memberAuthCacheService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RefreshTokenCookieService refreshTokenCookieService;
    private final AuthSessionService authSessionService;
    private final AdminMfaService adminMfaService;
    private final VisitorTrackingFilter visitorTrackingFilter;

    @Value("${app.cors.allowed-origin-patterns:https://docky.co.kr,https://www.docky.co.kr,http://localhost,http://localhost:*,http://127.0.0.1,http://127.0.0.1:*}")
    private String[] allowedOriginPatterns;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity httpSecurity) throws Exception {
        httpSecurity
                .headers().frameOptions().sameOrigin()
                .and()
                .csrf()
                .ignoringAntMatchers("/ws/chat/**", "/ws/chat-native")
                .disable()
                .cors(withDefaults())
                .sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                .and()
                .formLogin().disable()
                .httpBasic().disable()
                .logout().disable()
                .exceptionHandling()
                .authenticationEntryPoint(new MemberAuthenticationEntryPoint())
                .accessDeniedHandler(new MemberAccessDeniedHandler())
                .and()
                .apply(new CustomFilterConfigurer())
                .and()
                .authorizeHttpRequests(auth -> auth
                        .antMatchers(HttpMethod.POST, "/members", "/members/login").permitAll()
                        .antMatchers(HttpMethod.GET, "/members/check-email", "/members/levelRanks").permitAll()
                        .antMatchers(HttpMethod.POST, "/members/email-verification/send", "/members/email-verification/confirm").permitAll()
                        .antMatchers(HttpMethod.POST,
                                "/members/account-recovery/find-id",
                                "/members/account-recovery/password-reset/send",
                                "/members/account-recovery/password-reset/confirm",
                                "/members/account-recovery/password-reset/temporary-password").permitAll()
                        .antMatchers(HttpMethod.POST, "/auth/reissue").permitAll()
                        .antMatchers(HttpMethod.DELETE, "/auth/deleteRefreshToken").permitAll()
                        .antMatchers("/oauth2/**", "/login/oauth2/**").permitAll()
                        .antMatchers(HttpMethod.POST, "/sanctions/release-request").permitAll()
                        .antMatchers("/queue/**").permitAll()
                        .antMatchers("/api/queue/**").permitAll()
                        .antMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .antMatchers(HttpMethod.GET, "/actuator/prometheus", "/actuator/metrics", "/actuator/metrics/**").hasAnyRole(ADMIN_ROLES)
                        .antMatchers("/actuator/**").hasRole("MASTER")
                        .antMatchers(HttpMethod.GET, "/boards", "/boards/latest", "/boards/rankBoards").permitAll()
                        .antMatchers(HttpMethod.GET, "/boards/{board-id:[\\d]+}").permitAll()
                        .antMatchers(HttpMethod.GET, "/comments", "/comments/{comment-id:[\\d]+}").permitAll()
                        .antMatchers(HttpMethod.GET, "/file/**", "/image/view", "/image/variant").permitAll()
                        .antMatchers(HttpMethod.GET, "/banners").permitAll()
                        .antMatchers(HttpMethod.POST, "/banners/events").permitAll()
                        .antMatchers(HttpMethod.GET, "/streaming/videos/*/thumbnail").permitAll()
                        .antMatchers(HttpMethod.GET, "/streaming/videos/*/playlist.m3u8").permitAll()
                        .antMatchers(HttpMethod.GET, "/streaming/videos/*/hls/**").permitAll()
                        .antMatchers("/ai/**").hasAnyRole(USER_ROLES)
                        .antMatchers("/chat/**").hasAnyRole(USER_ROLES)
                        .antMatchers("/game/**").hasAnyRole(USER_ROLES)
                        .antMatchers("/realtime/**").hasAnyRole(USER_ROLES)
                        .antMatchers("/optimizer/**", "/api/optimizer/**").hasAnyRole(USER_ROLES)
                        .antMatchers("/addresses/**", "/places/**", "/news/**").hasAnyRole(USER_ROLES)
                        .antMatchers("/parking/**", "/restrooms/**", "/libraries/**", "/medical/**", "/bunkers/**").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.POST, "/reports").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.GET, "/reports/my").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.GET, "/members").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.GET, "/members/list").hasAnyRole(USER_ROLES)
                        .antMatchers("/members/**").hasAnyRole(USER_ROLES)
                        .antMatchers("/todos/**").hasAnyRole(USER_ROLES)
                        .antMatchers("/streaming/videos/**").hasAnyRole(USER_ROLES)
                        .antMatchers("/admin/roles/**").hasRole("MASTER")
                        .antMatchers("/admin/**").hasAnyRole(ADMIN_ROLES)
                        .antMatchers(HttpMethod.GET, "/stats/anomalies").hasAnyRole(ADMIN_ROLES)
                        .antMatchers("/stats/**").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.POST, "/image/upload").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.POST, "/boards/free", "/boards/eco", "/boards/green").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.POST, "/boards").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.PATCH, "/boards/{board-id:[\\d]+}").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.DELETE, "/boards/{board-id:[\\d]+}").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.DELETE, "/boards/{board-id:[\\d]+}/files/{file-id:[\\d]+}").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.DELETE, "/boards").hasRole("ADMIN")
                        .antMatchers("/boards/{board-id:[\\d]+}/*").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.POST, "/comments").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.PATCH, "/comments/{comment-id:[\\d]+}").hasAnyRole(USER_ROLES)
                        .antMatchers(HttpMethod.DELETE, "/comments/{comment-id:[\\d]+}").hasAnyRole(USER_ROLES)
                        .antMatchers("/comments/{comment-id:[\\d]+}/*").hasAnyRole(USER_ROLES)
                        .antMatchers("/ws/chat/**", "/ws/chat-native").permitAll()
                        .anyRequest().authenticated()
                )
                .oauth2Login()
                .authorizationEndpoint()
                .authorizationRequestRepository(cookieOAuth2AuthorizationRequestRepository)
                .and()
                .userInfoEndpoint()
                .userService(customOauth2UserService)
                .and()
                .failureHandler((request, response, exception) -> {
                    cookieOAuth2AuthorizationRequestRepository.removeAuthorizationRequest(request, response);
                    response.sendRedirect("/login?error=oauth2");
                })
                .successHandler(oauth2MemberSuccessHandler);

        return httpSecurity.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    // SecurityFilterChain에 명시 등록된 VisitorTrackingFilter가 서블릿 필터 체인에 이중 등록되지 않도록 차단한다.
    @Bean
    public FilterRegistrationBean<VisitorTrackingFilter> visitorTrackingFilterRegistration(VisitorTrackingFilter filter) {
        FilterRegistrationBean<VisitorTrackingFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration corsConfiguration = new CorsConfiguration();
        corsConfiguration.setAllowedOriginPatterns(Arrays.asList(allowedOriginPatterns));
        corsConfiguration.setAllowedMethods(Arrays.asList("GET", "POST", "DELETE", "PATCH", "PUT", "OPTIONS"));
        corsConfiguration.setAllowedHeaders(Arrays.asList("*"));
        corsConfiguration.addExposedHeader("Authorization");
        corsConfiguration.addExposedHeader("X-Total-Count");
        corsConfiguration.addExposedHeader("X-Total-Pages");
        corsConfiguration.addExposedHeader("X-Page-Number");
        corsConfiguration.addExposedHeader("X-Page-Size");
        corsConfiguration.addExposedHeader("X-Request-Id");

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfiguration);

        return source;
    }

    public class CustomFilterConfigurer extends AbstractHttpConfigurer<CustomFilterConfigurer, HttpSecurity> {
        @Override
        public void configure(HttpSecurity builder) throws Exception {
            AuthenticationManager authenticationManager = builder.getSharedObject(AuthenticationManager.class);

            JwtAuthenticationFilter jwtAuthenticationFilter =
                    new JwtAuthenticationFilter(authenticationManager, jwtTokenizer, redisTemplate, refreshTokenRepository, refreshTokenCookieService, loginAttemptRateLimiter, authSessionService);

            jwtAuthenticationFilter.setFilterProcessesUrl("/members/login");
            jwtAuthenticationFilter.setAuthenticationSuccessHandler(new MemberAuthenticationSuccessHandler());
            jwtAuthenticationFilter.setAuthenticationFailureHandler(memberAuthenticationFailureHandler);

            JwtVerificationFilter jwtVerificationFilter = new JwtVerificationFilter(jwtTokenizer, authorityUtils, redisTemplate, memberAuthCacheService);
            AdminMfaFilter adminMfaFilter = new AdminMfaFilter(adminMfaService, memberAuthCacheService);

            JwtLogoutFilter jwtLogoutFilter =
                    new JwtLogoutFilter(
                    new MemberLogoutSuccessHandler(),
                    new MemberLogoutHandler(jwtTokenizer, redisTemplate, refreshTokenCookieService, authSessionService));

            jwtLogoutFilter.setFilterProcessesUrl("/members/logout");

            builder.addFilter(jwtAuthenticationFilter)
                    .addFilterAfter(jwtVerificationFilter, JwtAuthenticationFilter.class)
                    .addFilterAfter(adminMfaFilter, JwtVerificationFilter.class)
                    .addFilterAfter(visitorTrackingFilter, AdminMfaFilter.class)
                    .addFilterAfter(jwtLogoutFilter, VisitorTrackingFilter.class);
        }
    }
}
