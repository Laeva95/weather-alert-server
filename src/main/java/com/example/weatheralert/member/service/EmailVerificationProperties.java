package com.example.weatheralert.member.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * application.yml의 email-verification.* 설정
 *
 * @param baseUrl        인증 링크 앞부분 (배포하면 실제 도메인으로)
 * @param tokenValidity  인증 링크 유효 시간
 * @param resendInterval 인증 메일 재발송 최소 간격
 */
@ConfigurationProperties("email-verification")
public record EmailVerificationProperties(
	@DefaultValue("http://localhost:8080") String baseUrl,
	@DefaultValue("24h") Duration tokenValidity,
	@DefaultValue("1m") Duration resendInterval
) {
}
