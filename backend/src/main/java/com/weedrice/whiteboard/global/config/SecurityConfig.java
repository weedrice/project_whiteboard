package com.weedrice.whiteboard.global.config;

import com.weedrice.whiteboard.domain.agent.service.AgentAuthService;
import com.weedrice.whiteboard.global.security.JwtAuthenticationFilter;
import com.weedrice.whiteboard.global.security.JwtAuthenticationEntryPoint;
import com.weedrice.whiteboard.global.security.AgentAuthenticationFilter;

import com.weedrice.whiteboard.global.security.oauth.CustomOAuth2UserService;
import com.weedrice.whiteboard.global.security.oauth.OAuth2SuccessHandler;
import com.weedrice.whiteboard.global.ratelimit.RateLimitHeaderWriter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.Collections;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

        private final JwtAuthenticationFilter jwtAuthenticationFilter;
        private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
        private final CustomOAuth2UserService customOAuth2UserService;
        private final OAuth2SuccessHandler oAuth2SuccessHandler;
        private final ObjectProvider<AgentAuthenticationFilter> agentAuthenticationFilterProvider;
        private final ObjectProvider<ClientRegistrationRepository> clientRegistrationRepositoryProvider;

        @Value("${app.frontend-url}")
        private String frontendUrl;

        @Value("${management.server.port:8081}")
        private int managementPort;

        @Value("${app.agent.internal-secret:}")
        private String agentInternalSecret;

        public SecurityConfig(
                        JwtAuthenticationFilter jwtAuthenticationFilter,
                        JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint,
                        CustomOAuth2UserService customOAuth2UserService,
                        OAuth2SuccessHandler oAuth2SuccessHandler,
                        ObjectProvider<AgentAuthenticationFilter> agentAuthenticationFilterProvider,
                        ObjectProvider<ClientRegistrationRepository> clientRegistrationRepositoryProvider) {
                this.jwtAuthenticationFilter = jwtAuthenticationFilter;
                this.jwtAuthenticationEntryPoint = jwtAuthenticationEntryPoint;
                this.customOAuth2UserService = customOAuth2UserService;
                this.oAuth2SuccessHandler = oAuth2SuccessHandler;
                this.agentAuthenticationFilterProvider = agentAuthenticationFilterProvider;
                this.clientRegistrationRepositoryProvider = clientRegistrationRepositoryProvider;
        }

        @Bean
        public PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder();
        }

        @Bean
        @ConditionalOnBean(AgentAuthService.class)
        public AgentAuthenticationFilter agentAuthenticationFilter(AgentAuthService agentAuthService) {
                return new AgentAuthenticationFilter(agentAuthService, agentInternalSecret);
        }

        @Bean
        public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
                http
                                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                                .csrf(AbstractHttpConfigurer::disable)
                                .exceptionHandling(exceptionHandling -> exceptionHandling
                                                .authenticationEntryPoint(jwtAuthenticationEntryPoint))
                                .sessionManagement(session -> session
                                                .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                                .authorizeHttpRequests(auth -> auth
                                                .requestMatchers(request -> request.getLocalPort() == managementPort
                                                                && "GET".equals(request.getMethod())
                                                                && "/actuator/info".equals(request.getServletPath()))
                                                .permitAll()
                                                .requestMatchers("/api/v1/users/me", "/api/v1/users/me/**",
                                                                "/api/v1/users/mention-candidates",
                                                                "/api/v1/search/recent", "/api/v1/search/recent/**")
                                                .authenticated()
                                                .requestMatchers("/api/v1/agents/register").permitAll()
                                                .requestMatchers("/api/v1/auth/**", "/api/v1/codes/**",
                                                                "/actuator/health",
                                                                "/actuator/prometheus")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.GET,
                                                                "/api/v1/emoticons/my",
                                                                "/api/v1/emoticons/purchased")
                                                .authenticated()
                                                .requestMatchers(HttpMethod.GET,
                                                                "/files/**",
                                                                "/api/v1/files/**",
                                                                "/api/v1/home/**",
                                                                "/api/v1/boards/**", // /boards 로 시작하는 모든 GET 요청 허용
                                                                "/api/v1/posts/**", // /posts 로 시작하는 모든 GET 요청 허용 (상세 조회
                                                                                    // 등)
                                                                "/api/v1/comments/**", // /comments 로 시작하는 모든 GET 요청 허용
                                                                                       // (답글 조회 등)
                                                                "/api/v1/tags/**",
                                                                "/api/v1/search",
                                                                "/api/v1/search/posts",
                                                                "/api/v1/search/semantic",
                                                                "/api/v1/search/popular",
                                                                "/api/v1/shop/items/**",
                                                                "/api/v1/ads",
                                                                "/api/v1/common-codes/*/details",
                                                              "/api/v1/users/*",
                                                              "/api/v1/users/*/posts",
                                                              "/api/v1/users/*/comments",
                                                              "/api/v1/users/*/badges",
                                                              "/api/v1/emoticons/**", // /emoticons 로 시작하는 모든 GET 요청 허용
                                                              "/api/v1/configs/public", // Public Configs
                                                              "/api/v1/push/public-key")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.POST,
                                                                "/api/v1/push/subscription-recovery-status",
                                                                "/api/v1/ads/{adId}/impression", // 광고 노출 기록 허용
                                                                "/api/v1/ads/{adId}/click", // 광고 클릭 기록 허용
                                                                "/api/v1/posts/*/view" // 게시글 조회수 증가 허용
                                                )
                                                .permitAll()
                                                .requestMatchers(HttpMethod.POST, "/api/v1/security/csp-report")
                                                .permitAll()
                                                .requestMatchers(HttpMethod.POST, "/api/v1/logs/client")
                                                .permitAll()
                                                .anyRequest().authenticated())
                                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

                if (clientRegistrationRepositoryProvider.getIfAvailable() != null) {
                        http.oauth2Login(oauth2 -> oauth2
                                        .userInfoEndpoint(userInfo -> userInfo
                                                        .userService(customOAuth2UserService))
                                        .successHandler(oAuth2SuccessHandler));
                }

                AgentAuthenticationFilter agentAuthenticationFilter = agentAuthenticationFilterProvider
                                .getIfAvailable();
                if (agentAuthenticationFilter != null) {
                        http.addFilterBefore(agentAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
                }

                return http.build();
        }

        @Bean
        public CorsConfigurationSource corsConfigurationSource() {
                CorsConfiguration configuration = new CorsConfiguration();
                
                // 허용할 Origin 설정 (프론트엔드 URL)
                configuration.setAllowedOrigins(Collections.singletonList(frontendUrl));
                
                // 허용할 HTTP 메서드 (프론트엔드에서 사용하는 모든 메서드)
                configuration.setAllowedMethods(
                                Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
                
                // 허용할 헤더 (프론트엔드에서 실제로 사용하는 헤더만 명시)
                // - Authorization: JWT 토큰 인증
                // - Content-Type: JSON 및 multipart/form-data 요청
                // - Accept: 응답 형식 지정 (선택적)
                                configuration.setAllowedHeaders(Arrays.asList(
                                                "Authorization",
                                                "Content-Type",
                                                "Accept",
                                                "X-NoviIs-Agent",
                                                "X-NoviIs-Internal-Secret"
                                ));
                
                // 클라이언트가 접근할 수 있는 응답 헤더
                // Content-Type과 Content-Length는 CORS safelisted 응답 헤더라 명시하지 않아도
                // 읽을 수 있다. rate limit 헤더는 safelist에 없으므로 여기에 노출해야
                // 브라우저 JS가 읽을 수 있다.
                configuration.setExposedHeaders(Arrays.asList(
                                RateLimitHeaderWriter.HEADER_LIMIT,
                                RateLimitHeaderWriter.HEADER_REMAINING,
                                RateLimitHeaderWriter.HEADER_RESET,
                                RateLimitHeaderWriter.HEADER_RETRY_AFTER
                ));
                
                // 인증 정보(쿠키, Authorization 헤더) 허용
                configuration.setAllowCredentials(true);
                
                // Preflight 요청 캐시 시간 (초 단위)
                // 브라우저가 OPTIONS 요청을 캐시하는 시간
                configuration.setMaxAge(3600L); // 1시간

                UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
                source.registerCorsConfiguration("/**", configuration);
                return source;
        }
}
