package com.example.weatheralert.forecast.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;

class KmaHealthIndicatorTest {

	private final Clock clock = Clock.fixed(Instant.parse("2026-12-12T00:00:00Z"), ZoneId.of("Asia/Seoul"));
	private final KmaApiStatus status = new KmaApiStatus(clock);

	private KmaHealthIndicator indicator(String serviceKey) {
		KmaProperties properties = new KmaProperties("https://kma.test", serviceKey,
			Duration.ofSeconds(3), Duration.ofSeconds(5), 1500);
		return new KmaHealthIndicator(status, properties);
	}

	@Test
	@DisplayName("서비스키가 없으면 UNKNOWN")
	void 서비스키_없음() {
		assertThat(indicator("").health().getStatus()).isEqualTo(Status.UNKNOWN);
	}

	@Test
	@DisplayName("아직 호출하지 않았으면 UNKNOWN (전체 health에는 영향 없음)")
	void 호출_전() {
		assertThat(indicator("key").health().getStatus()).isEqualTo(Status.UNKNOWN);
	}

	@Test
	@DisplayName("마지막 호출이 성공이면 UP")
	void 성공() {
		status.recordSuccess();

		Health health = indicator("key").health();
		assertThat(health.getStatus()).isEqualTo(Status.UP);
		assertThat(health.getDetails()).containsEntry("lastSuccessAt", "2026-12-12T09:00")
			.containsEntry("consecutiveFailures", 0);
	}

	@Test
	@DisplayName("마지막 호출이 실패면 DEGRADED + 실패 이유. 다시 성공하면 UP")
	void 실패_후_회복() {
		status.recordSuccess();
		status.recordFailure("HTTP 500");
		status.recordFailure("HTTP 500");

		Health failing = indicator("key").health();
		assertThat(failing.getStatus()).isEqualTo(KmaHealthIndicator.DEGRADED);
		assertThat(failing.getDetails()).containsEntry("lastFailureReason", "HTTP 500")
			.containsEntry("consecutiveFailures", 2);

		status.recordSuccess();
		assertThat(indicator("key").health().getStatus()).isEqualTo(Status.UP);
	}
}
