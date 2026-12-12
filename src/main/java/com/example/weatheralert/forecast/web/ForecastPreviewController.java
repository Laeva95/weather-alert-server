package com.example.weatheralert.forecast.web;

import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.service.ForecastService;
import com.example.weatheralert.forecast.service.PrecipitationAmounts;
import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.region.service.RegionService;
import java.time.Clock;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 날씨 미리보기 화면: 지역을 고르면 오늘 요약과 앞으로 24시간의 시간별 예보를 보여준다. */
@Controller
@RequiredArgsConstructor
public class ForecastPreviewController {

	private final RegionService regionService;
	private final ForecastService forecastService;
	private final Clock clock;

	/**
	 * 오늘 예보 요약 HTML 조각 (구독 등록 화면에서 지역을 고르면 fetch로 불러와 끼워 넣는다).
	 * JSON API(/api/v1/forecasts)를 JS로 그리는 대신, 서버가 같은 Thymeleaf 조각을 렌더링한다.
	 */
	@GetMapping("/forecast/summary")
	public String summary(@RequestParam Long regionId, Model model) {
		addForecast(regionId, model);
		return "forecast/summary :: card";
	}

	@GetMapping("/forecast")
	public String preview(@RequestParam(required = false) Long regionId, Model model) {
		model.addAttribute("regions", regionService.findAll());
		model.addAttribute("selectedRegionId", regionId);
		if (regionId != null) {
			addForecast(regionId, model);
			addHourly(regionId, model);
		}
		return "forecast/preview";
	}

	private void addForecast(Long regionId, Model model) {
		try {
			DailyForecast forecast = forecastService.getTodayForecast(regionId);
			model.addAttribute("forecast", forecast);
			model.addAttribute("precipitationAmount", PrecipitationAmounts.dailyTotal(forecast.hourly()));
		} catch (BusinessException e) {
			// 화면에서는 에러 페이지 대신 안내 문구로 보여준다
			model.addAttribute("errorMessage", e.getDetail());
		}
	}

	/** 시간별 표 (미리보기 화면에만). 요약이 실패했으면 같은 이유로 실패하므로 다시 조회하지 않는다 */
	private void addHourly(Long regionId, Model model) {
		if (model.containsAttribute("errorMessage")) {
			return;
		}
		try {
			model.addAttribute("hourlyForecasts", forecastService.getNext24Hours(regionId));
			model.addAttribute("today", LocalDate.now(clock));
		} catch (BusinessException e) {
			model.addAttribute("errorMessage", e.getDetail());
		}
	}
}
