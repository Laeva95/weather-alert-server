package com.example.weatheralert.global.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * JWT 설정 (application.yml의 jwt.*).
 *
 * @param secret               HS256 서명 키. Base64 문자열, 디코딩해서 32바이트 이상. 환경변수 JWT_SECRET으로만 주입
 * @param issuer               토큰 발급자(iss). 검증할 때 같은지 확인
 * @param accessTokenValidity  Access Token 유효 시간 (짧게: 탈취돼도 피해 시간을 줄임)
 * @param refreshTokenValidity Refresh Token 유효 시간 (길게: 앱에서 매번 로그인하지 않도록)
 */
@ConfigurationProperties("jwt")
public record JwtProperties(
	String secret,
	/** true면 secret이 없을 때 임시 키를 만들지 않고 시작을 멈춘다 (prod) */
	boolean requireSecret,
	@DefaultValue("weather-alert") String issuer,
	@DefaultValue("30m") Duration accessTokenValidity,
	@DefaultValue("14d") Duration refreshTokenValidity
) {
}
