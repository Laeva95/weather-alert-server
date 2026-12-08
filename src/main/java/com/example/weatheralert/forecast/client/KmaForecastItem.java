package com.example.weatheralert.forecast.client;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * 기상청 예보 항목 1개 (예: 2026-12-08 15:00의 TMP = "5").
 * 값은 카테고리마다 형식이 달라서(PCP는 "강수없음" 같은 문자열) 문자열 그대로 둔다.
 */
public record KmaForecastItem(String category, LocalDate forecastDate, LocalTime forecastTime, String value) {
}
