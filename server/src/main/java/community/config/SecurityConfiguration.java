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
import community.auth.oauth2.CookieOAuth2AuthorizationRequestRepository;
import community.auth.oauth2.CustomOauth2UserService;
import community.auth.oauth2.Oauth2MemberSuccessHandler;
import community.auth.refreshtoken.RefreshTokenRepository;
import community.auth.utils.CustomAuthorityUtils;
import community.member.repository.MemberRepository;
import community.stats.filter.VisitorTrackingFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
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

    private final JwtTokenizer jwtTokenizer;
    private final CustomAuthorityUtils authorityUtils;
    private final RedisTemplate<String, String> redisTemplate;
    private final CustomOauth2UserService customOauth2UserService;
    private final Oauth2MemberSuccessHandler oauth2MemberSuccessHandler;
    private final CookieOAuth2AuthorizationRequestRepository cookieOAuth2AuthorizationRequestRepository;
    private final MemberAuthenticationFailureHandler memberAuthenticationFailureHandler;
    private final MemberRepository memberRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final VisitorTrackingFilter visitorTrackingFilter;

    @Value("${app.cors.allowed-origin-patterns:https://ctfmon.shop,https://www.ctfmon.shop,http://localhost,http://localhost:*,http://127.0.0.1,http://127.0.0.1:*}")
    private String[] allowedOriginPatterns;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity httpSecurity) throws Exception {
        httpSecurity
                .headers().frameOptions().sameOrigin()
                .and()
                .csrf()
                .ignoringAntMatchers("/ws/chat/**")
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
                        .antMatchers(HttpMethod.POST, "/members").permitAll()
                        .antMatchers(HttpMethod.POST, "/sanctions/release-request").permitAll()
                        .antMatchers("/optimizer/**").permitAll()
                        .antMatchers("/api/optimizer/**").permitAll()
                        .antMatchers("/queue/**").permitAll()
                        .antMatchers("/api/queue/**").permitAll()
                        .antMatchers("/ai/**").hasAnyRole("USER", "ADMIN", "MASTER")
                        .antMatchers(HttpMethod.POST, "/reports").hasRole("USER")
                        .antMatchers(HttpMethod.GET, "/reports/my").hasRole("USER")
                        .antMatchers("/members/level/**").hasRole("USER")
                        .antMatchers("/todos/**").hasRole("USER")
                        .antMatchers("/game/las-vegas/**").hasRole("USER")
                        .antMatchers("/game/catan/**").hasRole("USER")
                        .antMatchers("/game/blokus/**").hasRole("USER")
                        .antMatchers("/game/mahe/**").hasRole("USER")
                        .antMatchers("/game/dalmuti/**").hasRole("USER")
                        .antMatchers(HttpMethod.GET, "/streaming/videos/*/thumbnail").permitAll()
                        .antMatchers(HttpMethod.GET, "/streaming/videos/*/playlist.m3u8").permitAll()
                        .antMatchers(HttpMethod.GET, "/streaming/videos/*/hls/**").permitAll()
                        .antMatchers("/streaming/videos/**").hasRole("USER")
                        .antMatchers("/admin/roles/**").hasRole("MASTER")
                        .antMatchers("/admin/**").hasAnyRole("ADMIN", "MASTER")
                        .antMatchers(HttpMethod.GET, "/stats/anomalies").hasAnyRole("ADMIN", "MASTER")
                        .antMatchers("/members/{member-id:[\\d]+}/**").hasRole("USER")

                        .antMatchers(HttpMethod.GET, "/boards/*").permitAll()
                        .antMatchers(HttpMethod.GET, "/file/**").permitAll()
                        .antMatchers(HttpMethod.GET, "/chat/file/**").permitAll()

                        .antMatchers(HttpMethod.POST, "/image/upload").hasRole("USER")
                        .antMatchers(HttpMethod.POST, "/boards/free").hasRole("USER")
                        .antMatchers(HttpMethod.POST, "/boards/eco").hasRole("USER")
                        .antMatchers(HttpMethod.POST, "/boards/green").hasRole("USER")
                        .antMatchers(HttpMethod.PATCH, "/boards/{board-id:[\\d]+}").hasAnyRole("USER", "ADMIN")
                        .antMatchers(HttpMethod.DELETE, "/boards/{board-id:[\\d]+}").hasAnyRole("USER", "ADMIN")
                        .antMatchers(HttpMethod.DELETE, "/boards/{board-id:[\\d]+}/files/{file-id:[\\d]+}").hasAnyRole("USER", "ADMIN")
                        .antMatchers(HttpMethod.DELETE, "/boards").hasRole("ADMIN")
                        .antMatchers("/boards/{board-id:[\\d]+}/*").hasRole("USER")

                        .antMatchers(HttpMethod.GET, "/comments/*").permitAll()
                        .antMatchers(HttpMethod.POST, "/comments").hasRole("USER")
                        .antMatchers(HttpMethod.PATCH, "/comments/{comment-id:[\\d]+}").hasAnyRole("USER", "ADMIN")
                        .antMatchers(HttpMethod.DELETE, "/comments/{comment-id:[\\d]+}").hasAnyRole("USER", "ADMIN")
                        .antMatchers("/comments/{comment-id:[\\d]+}/*").hasRole("USER")
                        .antMatchers("/ws/chat/**").permitAll()
                        .anyRequest().permitAll()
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

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration corsConfiguration = new CorsConfiguration();
        corsConfiguration.setAllowedOriginPatterns(Arrays.asList(allowedOriginPatterns));
        corsConfiguration.setAllowedMethods(Arrays.asList("GET", "POST", "DELETE", "PATCH", "PUT", "OPTIONS"));
        corsConfiguration.setAllowedHeaders(Arrays.asList("*"));
        corsConfiguration.addExposedHeader("Authorization");
        corsConfiguration.addExposedHeader("Refresh");
        corsConfiguration.addExposedHeader("X-Total-Count");
        corsConfiguration.addExposedHeader("X-Total-Pages");
        corsConfiguration.addExposedHeader("X-Page-Number");
        corsConfiguration.addExposedHeader("X-Page-Size");

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfiguration);

        return source;
    }

    public class CustomFilterConfigurer extends AbstractHttpConfigurer<CustomFilterConfigurer, HttpSecurity> {
        @Override
        public void configure(HttpSecurity builder) throws Exception {
            AuthenticationManager authenticationManager = builder.getSharedObject(AuthenticationManager.class);

            JwtAuthenticationFilter jwtAuthenticationFilter =
                    new JwtAuthenticationFilter(authenticationManager, jwtTokenizer, redisTemplate, refreshTokenRepository);

            jwtAuthenticationFilter.setFilterProcessesUrl("/members/login");
            jwtAuthenticationFilter.setAuthenticationSuccessHandler(new MemberAuthenticationSuccessHandler());
            jwtAuthenticationFilter.setAuthenticationFailureHandler(memberAuthenticationFailureHandler);

            JwtVerificationFilter jwtVerificationFilter = new JwtVerificationFilter(jwtTokenizer, authorityUtils, redisTemplate);

            JwtLogoutFilter jwtLogoutFilter =
                    new JwtLogoutFilter(
                            new MemberLogoutSuccessHandler(),
                            new MemberLogoutHandler(jwtTokenizer, redisTemplate));

            jwtLogoutFilter.setFilterProcessesUrl("/members/logout");

            builder.addFilter(jwtAuthenticationFilter)
                    .addFilterAfter(jwtVerificationFilter, JwtAuthenticationFilter.class)
                    .addFilterAfter(visitorTrackingFilter, JwtVerificationFilter.class)
                    .addFilterAfter(jwtLogoutFilter, JwtLogoutFilter.class);
        }
    }
}
