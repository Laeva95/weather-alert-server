package com.example.weatheralert.forecast.client;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;
import org.springframework.stereotype.Component;

/**
 * /actuator/health 의 "kma" 항목. 빈 이름(kmaHealthIndicator)에서 "HealthIndicator"를 뺀 이름이 항목 이름이 된다.
 *
 * <ul>
 *   <li>UNKNOWN: 서비스키가 없거나, 서버가 켜진 뒤 아직 한 번도 호출하지 않음</li>
 *   <li>UP: 마지막 호출 성공</li>
 *   <li>DEGRADED: 마지막 호출 실패 (알림이 "예보 조회 실패"로 기록되는 중). HTTP는 200 (application.yml status 설정)</li>
 * </ul>
 */
@Component
public class KmaHealthIndicator implements HealthIndicator {

	public static final Status DEGRADED = new Status("DEGRADED", "기상청 API 호출이 실패하고 있습니다");

	private final KmaApiStatus status;
	private final KmaProperties properties;

	public KmaHealthIndicator(KmaApiStatus status, KmaProperties properties) {
		this.status = status;
		this.properties = properties;
	}

	@Override
	public Health health() {
		if (!properties.hasServiceKey()) {
			return Health.unknown().withDetail("reason", "KMA_SERVICE_KEY가 설정되지 않았습니다").build();
		}
		KmaApiStatus.Snapshot s = status.snapshot();
		if (s.neverCalled()) {
			return Health.unknown().withDetail("reason", "서버 시작 후 아직 호출하지 않았습니다").build();
		}
		Health.Builder builder = s.failing() ? Health.status(DEGRADED) : Health.up();
		if (s.lastSuccessAt() != null) {
			builder.withDetail("lastSuccessAt", s.lastSuccessAt().toString());
		}
		if (s.lastFailureAt() != null) {
			builder.withDetail("lastFailureAt", s.lastFailureAt().toString())
				.withDetail("lastFailureReason", s.lastFailureReason());
		}
		return builder.withDetail("consecutiveFailures", s.consecutiveFailures()).build();
	}
}
