package com.example.weatheralert.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

/**
 * 보안 설정. SecurityFilterChain을 2개로 나눈다 (CLAUDE.md 7번).
 * <ol>
 *   <li>@Order(1) /api/** : 앱용. 세션 없음(stateless). 지금은 공개 API만 허용, 나머지는 401.
 *       Phase 6에서 JWT 인증 필터를 붙인다.</li>
 *   <li>@Order(2) 나머지 : 웹 화면. 폼 로그인 + 세션 + CSRF.</li>
 * </ol>
 * 요청은 위에서부터 securityMatcher가 맞는 첫 번째 체인 하나만 탄다.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

	/** 웹, API 모두 로그인 없이 볼 수 있는 공개 API (GET만) */
	private static final String[] PUBLIC_API_GET = {"/api/v1/regions/**", "/api/v1/forecasts/**"};

	private static final String[] PUBLIC_WEB = {
		"/", "/login", "/signup", "/forecast", "/verify-email",
		"/css/**", "/js/**", "/images/**", "/favicon.ico",
		"/error", "/actuator/health"
	};

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	@Order(1)
	public SecurityFilterChain apiFilterChain(HttpSecurity http) throws Exception {
		http
			.securityMatcher("/api/**")
			.authorizeHttpRequests(auth -> auth
				.requestMatchers(HttpMethod.GET, PUBLIC_API_GET).permitAll()
				.anyRequest().denyAll()) // Phase 6: authenticated() + JWT
			// 세션/쿠키를 쓰지 않으므로 CSRF 공격 대상이 아니다 → 끈다
			.csrf(AbstractHttpConfigurer::disable)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.formLogin(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable)
			// 앱은 로그인 페이지로 리다이렉트하면 안 된다 → 401 상태코드만 (Phase 6에서 ProblemDetail 본문 추가)
			.exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
		return http.build();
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
