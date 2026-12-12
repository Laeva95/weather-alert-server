package com.example.weatheralert.global.config;

import com.example.weatheralert.global.ratelimit.RateLimitFilter;
import com.example.weatheralert.global.ratelimit.RateLimitProperties;
import com.example.weatheralert.global.security.ApiAccessDeniedHandler;
import com.example.weatheralert.global.security.ApiAuthenticationEntryPoint;
import com.example.weatheralert.global.security.ApiProblemWriter;
import com.example.weatheralert.global.security.JwtMemberAuthenticationConverter;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 보안 설정. SecurityFilterChain을 2개로 나눈다 (CLAUDE.md 7번).
 * <ol>
 *   <li>@Order(1) /api/** : 앱용. 세션 없음(stateless), JWT(Bearer) 인증, 호출 횟수 제한.</li>
 *   <li>@Order(2) 나머지 : 웹 화면. 폼 로그인 + 세션 + CSRF.</li>
 * </ol>
 * 요청은 위에서부터 securityMatcher가 맞는 첫 번째 체인 하나만 탄다.
 * 그래서 웹 세션 쿠키로 /api를 호출해도 인증되지 않고, JWT로 웹 화면을 열 수도 없다.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

	/** 로그인 없이 쓸 수 있는 공개 API (GET만) */
	private static final String[] PUBLIC_API_GET = {"/api/v1/regions/**", "/api/v1/forecasts/**"};

	/** 회원가입, 로그인, 재발급, 로그아웃: 토큰이 없거나 만료된 상태에서 부르는 API */
	private static final String AUTH_API = "/api/v1/auth/**";

	private static final String[] PUBLIC_WEB = {
		"/", "/login", "/signup", "/forecast", "/verify-email",
		"/css/**", "/js/**", "/images/**", "/webjars/**", "/favicon.ico",
		"/error", "/actuator/health", "/actuator/health/**", "/actuator/info"
	};

	/** Swagger UI와 OpenAPI 문서 (local 프로파일에서만 열림) */
	private static final String[] SWAGGER = {"/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**"};

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	@Order(1)
	public SecurityFilterChain apiFilterChain(HttpSecurity http, ApiAuthenticationEntryPoint entryPoint,
		ApiAccessDeniedHandler accessDeniedHandler, ApiProblemWriter problemWriter,
		RateLimitProperties rateLimitProperties, Clock clock) throws Exception {
		http
			.securityMatcher("/api/**")
			.authorizeHttpRequests(auth -> auth
				.requestMatchers(HttpMethod.GET, PUBLIC_API_GET).permitAll()
				.requestMatchers(HttpMethod.POST, AUTH_API).permitAll()
				.anyRequest().authenticated())
			// Authorization: Bearer {JWT} 헤더를 검증해서 로그인 상태로 만든다
			.oauth2ResourceServer(oauth2 -> oauth2
				.bearerTokenResolver(bearerTokenResolver())
				.jwt(jwt -> jwt.jwtAuthenticationConverter(new JwtMemberAuthenticationConverter()))
				.authenticationEntryPoint(entryPoint)
				.accessDeniedHandler(accessDeniedHandler))
			// 세션/쿠키를 쓰지 않으므로 CSRF 공격 대상이 아니다 → 끈다
			.csrf(AbstractHttpConfigurer::disable)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable)
			// 앱은 로그인 페이지로 리다이렉트하면 안 된다 → 401/403 ProblemDetail
			.exceptionHandling(ex -> ex
				.authenticationEntryPoint(entryPoint)
				.accessDeniedHandler(accessDeniedHandler))
			// JWT 인증 다음에 호출 횟수 제한 (회원 id로 셀 수 있도록)
			.addFilterAfter(new RateLimitFilter(rateLimitProperties, problemWriter, clock),
				BearerTokenAuthenticationFilter.class);
		return http.build();
	}

	/**
	 * 인증 API(/api/v1/auth/**)에서는 Authorization 헤더를 읽지 않는다.
	 * 앱이 모든 요청에 만료된 토큰을 붙여 보내도 재발급(refresh)은 막히지 않게 하기 위해서다.
	 */
	private static BearerTokenResolver bearerTokenResolver() {
		DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();
		return request -> request.getRequestURI().startsWith("/api/v1/auth/") ? null : delegate.resolve(request);
	}

	@Bean
	@Order(2)
	public SecurityFilterChain webFilterChain(HttpSecurity http, Environment environment) throws Exception {
		boolean local = environment.acceptsProfiles(Profiles.of("local"));

		http
			.authorizeHttpRequests(auth -> {
				auth.requestMatchers(PUBLIC_WEB).permitAll();
				if (local) {
					auth.requestMatchers("/h2-console/**").permitAll();
					auth.requestMatchers(SWAGGER).permitAll();
				}
				auth.anyRequest().authenticated();
			})
			.formLogin(form -> form
				.loginPage("/login")              // 직접 만든 로그인 화면 (GET)
				.loginProcessingUrl("/login")     // 로그인 처리 (POST, 스프링 시큐리티가 처리)
				.usernameParameter("email")
				.defaultSuccessUrl("/", false)    // 로그인 전에 가려던 페이지가 있으면 그쪽으로
				.failureUrl("/login?error")
				.permitAll())
			.logout(logout -> logout
				.logoutUrl("/logout")             // POST + CSRF 토큰 필요 (GET 로그아웃은 막혀 있음)
				.logoutSuccessUrl("/login?logout")
				.permitAll());
		// CSRF는 기본값(켜짐) 그대로. Thymeleaf의 th:action 폼에 _csrf 숨은 필드가 자동으로 들어간다.

		if (local) {
			http
				// H2 콘솔은 자체 로그인 폼(POST)을 쓰므로 CSRF 예외
				.csrf(csrf -> csrf.ignoringRequestMatchers("/h2-console/**"))
				// H2 콘솔은 iframe을 사용 → 같은 출처만 허용 (local에서만)
				.headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()));
		}
		return http.build();
	}
}
