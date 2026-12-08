package com.example.weatheralert.forecast.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.weatheralert.forecast.client.BaseDateTime;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BaseTimeCalculatorTest {

	private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	@ParameterizedTest(name = "{0} → {1} {2}")
	@DisplayName("현재 시각 → 조회 가능한 가장 최근 발표 시각")
	@CsvSource({
		// 자정 직후: 전날 23시
		"2026-12-08T00:00, 20261207, 2300",
		"2026-12-08T00:09, 20261207, 2300",
		"2026-12-08T00:10, 20261207, 2300",
		// 02시 발표 직후 10분 이내: 아직 전날 23시
		"2026-12-08T02:00, 20261207, 2300",
		"2026-12-08T02:09, 20261207, 2300",
		"2026-12-08T02:09:59, 20261207, 2300",
		// 정확히 10분 뒤부터 조회 가능
		"2026-12-08T02:10, 20261208, 0200",
		"2026-12-08T05:09, 20261208, 0200",
		"2026-12-08T05:10, 20261208, 0500",
		"2026-12-08T13:00, 20261208, 1100",
		"2026-12-08T23:09, 20261208, 2000",
		"2026-12-08T23:10, 20261208, 2300",
		"2026-12-08T23:59, 20261208, 2300",
	})
	void 발표시각_계산(String now, String expectedDate, String expectedTime) {
		BaseDateTime base = calculatorAt(LocalDateTime.parse(now)).latest();

		assertThat(base.baseDate()).isEqualTo(expectedDate);
		assertThat(base.baseTime()).isEqualTo(expectedTime);
	}

	@Test
	@DisplayName("연말 자정 직후에는 전년도 12월 31일 23시")
	void 연도_경계() {
		BaseDateTime base = calculatorAt(LocalDateTime.parse("2027-01-01T00:05")).latest();

		assertThat(base.baseDate()).isEqualTo("20261231");
		assertThat(base.baseTime()).isEqualTo("2300");
	}

	@Test
	@DisplayName("3월 1일 새벽에는 2월 마지막 날 23시 (윤년 아님)")
	void 월_경계() {
		BaseDateTime base = calculatorAt(LocalDateTime.parse("2027-03-01T01:00")).latest();

		assertThat(base.baseDate()).isEqualTo("20270228");
	}

	private static BaseTimeCalculator calculatorAt(LocalDateTime now) {
		Clock fixed = Clock.fixed(now.atZone(SEOUL).toInstant(), SEOUL);
		return new BaseTimeCalculator(fixed);
	}
}
