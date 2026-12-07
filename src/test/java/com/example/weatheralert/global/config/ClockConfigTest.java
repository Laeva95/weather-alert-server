package com.example.weatheralert.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class ClockConfigTest {

	@Test
	void Clock은_Asia_Seoul_시간대를_사용한다() {
		Clock clock = new ClockConfig().clock();

		assertThat(clock.getZone()).isEqualTo(ZoneId.of("Asia/Seoul"));
	}
}
