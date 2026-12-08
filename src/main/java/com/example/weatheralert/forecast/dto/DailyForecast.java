package com.example.weatheralert.forecast.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 하루 예보 요약. 웹 화면, API, (Phase 5) 알림 조건 판정이 모두 이 값을 쓴다.
 *
 * @param baseDateTime                발표 시각
 * @param minTemperature              최저기온(TMN). 이 발표에 TMN이 없으면 시간별 기온(TMP)의 최솟값
 * @param maxTemperature              최고기온(TMX). 없으면 TMP 최댓값
 * @param maxPrecipitationProbability 하루 중 최대 강수확률(%)
 * @param precipitationType           하루 중 가장 많이 나타난 강수형태 (강수가 없으면 NONE)
 * @param sky                         하루 중 가장 많이 나타난 하늘상태 (같으면 더 흐린 쪽)
 */
public record DailyForecast(
	Long regionId,
	String regionName,
	LocalDate date,
	LocalDateTime baseDateTime,
	Double minTemperature,
	Double maxTemperature,
	Integer maxPrecipitationProbability,
	PrecipitationType precipitationType,
	SkyCondition sky,
	List<HourlyForecast> hourly
) {
}
