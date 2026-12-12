package com.example.weatheralert.forecast.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 지금부터 24시간의 시간별 예보. 자정을 넘으면 다음 날까지 이어진다 (각 항목의 date로 구분).
 *
 * @param baseDateTime 발표 시각
 */
public record HourlyForecasts(
	Long regionId,
	String regionName,
	LocalDateTime baseDateTime,
	List<HourlyForecast> hourly
) {
}
