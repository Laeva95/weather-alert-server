package com.example.weatheralert.forecast.service;

import com.example.weatheralert.forecast.client.BaseDateTime;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * "지금 조회 가능한 가장 최근 발표 시각" 계산.
 *
 * <p>단기예보는 02, 05, 08, 11, 14, 17, 20, 23시에 발표되고, 약 10분 뒤부터 조회할 수 있다.
 * 그래서 현재 시각에서 10분을 뺀 시각 이전의 가장 최근 발표 시각을 고른다.
 * 예) 05:09 → 02:00, 05:10 → 05:00, 00:30 → 전날 23:00
 */
@Component
@RequiredArgsConstructor
public class BaseTimeCalculator {

	static final List<LocalTime> BASE_TIMES = List.of(
		LocalTime.of(2, 0), LocalTime.of(5, 0), LocalTime.of(8, 0), LocalTime.of(11, 0),
		LocalTime.of(14, 0), LocalTime.of(17, 0), LocalTime.of(20, 0), LocalTime.of(23, 0));

	static final Duration AVAILABLE_AFTER = Duration.ofMinutes(10);

	private final Clock clock;

	public BaseDateTime latest() {
		return latestAt(LocalDateTime.now(clock));
	}

	static BaseDateTime latestAt(LocalDateTime now) {
		// 10분을 빼 두면 "자정 직후 → 전날"도 날짜 계산이 자동으로 된다. (00:05 → 전날 23:55)
		LocalDateTime shifted = now.minus(AVAILABLE_AFTER);
		LocalTime time = shifted.toLocalTime();
		for (int i = BASE_TIMES.size() - 1; i >= 0; i--) {
			if (!time.isBefore(BASE_TIMES.get(i))) {
				return new BaseDateTime(shifted.toLocalDate(), BASE_TIMES.get(i));
			}
		}
		// 02:00 이전 → 전날 23시 발표
		return new BaseDateTime(shifted.toLocalDate().minusDays(1), LocalTime.of(23, 0));
	}
}
