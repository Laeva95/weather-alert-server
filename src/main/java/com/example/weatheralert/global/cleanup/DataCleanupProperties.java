package com.example.weatheralert.global.cleanup;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 오래된 데이터 정리 설정 (application.yml의 cleanup.*)
 *
 * @param enabled                  정리 스케줄러 사용 여부 (테스트에서는 끈다)
 * @param historyRetention         발송 이력 보관 기간
 * @param verificationTokenGrace   만료된 이메일 인증 토큰을 바로 지우지 않고 남겨 두는 기간.
 *                                 그동안 옛 링크를 누르면 "유효하지 않은 링크" 대신 "만료된 링크"로 안내할 수 있다.
 */
@ConfigurationProperties(prefix = "cleanup")
public record DataCleanupProperties(
	@DefaultValue("true") boolean enabled,
	@DefaultValue("30d") Duration historyRetention,
	@DefaultValue("7d") Duration verificationTokenGrace
) {
}
