package com.example.weatheralert.global.ratelimit;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * API 호출 횟수 제한 (application.yml의 rate-limit.*).
 *
 * @param enabled 끄면 제한 없음
 * @param auth    로그인/회원가입/재발급 (IP 기준)
 * @param general 그 외 /api/** (로그인 회원은 회원 기준, 아니면 IP 기준)
 */
@ConfigurationProperties("rate-limit")
public record RateLimitProperties(
	@DefaultValue("true") boolean enabled,
	@DefaultValue Policy auth,
	@DefaultValue Policy general
) {

	/**
	 * @param capacity 버킷 크기 = period 동안 허용하는 요청 수 (한 번에 몰아서 쓸 수도 있음)
	 * @param period   버킷이 가득 다시 차는 데 걸리는 시간
	 */
	public record Policy(@DefaultValue("60") int capacity, @DefaultValue("1m") Duration period) {
	}
}
