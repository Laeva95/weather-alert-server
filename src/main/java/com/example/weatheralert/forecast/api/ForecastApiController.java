package com.example.weatheralert.forecast.api;

import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.dto.HourlyForecasts;
import com.example.weatheralert.forecast.service.ForecastService;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

/** 예보 조회 API (인증 불필요). */
@Tag(name = "공개", description = "로그인 없이 호출 가능")
@SecurityRequirements
@RestController
@RequestMapping("/api/v1/forecasts")
@RequiredArgsConstructor
public class ForecastApiController {

	private final ForecastService forecastService;

	/**
	 * GET /api/v1/forecasts?regionId=1 (오늘. 23:10 이후에는 남은 시간이 없어 내일)
	 * GET /api/v1/forecasts?regionId=1&date=2026-12-09 (지정한 날짜, 약 3일 이내)
	 */
	@GetMapping
	public DailyForecast get(
		@RequestParam Long regionId,
		@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
		return date == null
			? forecastService.getTodayForecast(regionId)
			: forecastService.getFullDayForecast(regionId, date);
	}

	/** GET /api/v1/forecasts/hourly?regionId=1 (지금부터 24시간, 1시간 간격) */
	@GetMapping("/hourly")
	public HourlyForecasts hourly(@RequestParam Long regionId) {
		return forecastService.getNext24Hours(regionId);
	}

	/** GET /api/v1/forecasts/dates?regionId=1 (하루 예보를 볼 수 있는 날짜 목록. 좌우 이동 범위) */
	@GetMapping("/dates")
	public List<LocalDate> dates(@RequestParam Long regionId) {
		return forecastService.getAvailableDates(regionId);
	}
}
