package com.example.weatheralert.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;

/**
 * [임시] Phase 0 전용 보안 설정: 모든 요청 허용.
 * Phase 3에서 웹 세션 로그인 체인 + /api/** 체인으로 교체한다.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
			.authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
			// H2 콘솔은 POST 로그인 폼을 쓰므로 CSRF 예외 처리
			.csrf(csrf -> csrf.ignoringRequestMatchers("/h2-console/**"))
			// H2 콘솔은 iframe을 사용하므로 같은 출처만 허용
			.headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()));
		return http.build();
	}
}
