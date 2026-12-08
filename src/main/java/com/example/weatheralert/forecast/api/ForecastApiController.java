package com.example.weatheralert.forecast.api;

import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.service.ForecastService;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 예보 조회 API (인증 불필요). */
@RestController
@RequestMapping("/api/v1/forecasts")
@RequiredArgsConstructor
public class ForecastApiController {

	private final ForecastService forecastService;

	/**
	 * GET /api/v1/forecasts?regionId=1 (오늘)
	 * GET /api/v1/forecasts?regionId=1&date=2026-12-09 (지정한 날짜, 약 3일 이내)
	 */
	@GetMapping
	public DailyForecast get(
		@RequestParam Long regionId,
		@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		return date == null
			? forecastService.getTodayForecast(regionId)
			: forecastService.getDailyForecast(regionId, date);
	}
}
