package com.example.weatheralert.forecast.dto;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 시간대별 예보. 값이 없으면 null.
 *
 * @param precipitation   강수량 원문 (예: "강수없음", "1mm 미만", "30.0~50.0mm")
 * @param precipitationMm 강수량 하한값(mm). "강수없음"·"1mm 미만"은 0.0, 해석 불가면 null
 */
public record HourlyForecast(
	LocalDate date,
	LocalTime time,
	Double temperature,
	Integer precipitationProbability,
	PrecipitationType precipitationType,
	SkyCondition sky,
	String precipitation,
	Double precipitationMm,
	Integer humidity,
	Double windSpeed
) {
}
