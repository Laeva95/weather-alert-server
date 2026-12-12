package com.example.weatheralert.forecast.web;

import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.service.ForecastService;
import com.example.weatheralert.forecast.service.PrecipitationAmounts;
import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.region.service.RegionService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 날씨 미리보기 화면: 지역을 고르면 하루 요약과 시간별 예보를 보여준다.
 * date를 주면 그날 예보 (카드의 좌우 화살표), 없으면 오늘.
 */
@Controller
@RequiredArgsConstructor
public class ForecastPreviewController {

	private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("M월 d일 (E)", Locale.KOREAN);

	private final RegionService regionService;
	private final ForecastService forecastService;
	private final Clock clock;

	/**
	 * 하루 예보 요약 HTML 조각 (구독 등록 화면에서 지역을 고르거나 화살표를 누르면 fetch로 불러와 끼워 넣는다).
	 * JSON API(/api/v1/forecasts)를 JS로 그리는 대신, 서버가 같은 Thymeleaf 조각을 렌더링한다.
	 */
	@GetMapping("/forecast/summary")
	public String summary(@RequestParam Long regionId,
		@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date, Model model) {
		addForecast(regionId, date, model);
		return "forecast/summary :: card";
	}

	@GetMapping("/forecast")
	public String preview(@RequestParam(required = false) Long regionId,
		@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date, Model model) {
		model.addAttribute("regions", regionService.findAll());
		model.addAttribute("selectedRegionId", regionId);
		if (regionId != null) {
			addForecast(regionId, date, model);
			addHourly(regionId, model);
		}
		return "forecast/preview";
	}

	private void addForecast(Long regionId, LocalDate date, Model model) {
		try {
			List<LocalDate> dates = forecastService.getAvailableDates(regionId);
			if (date != null && !dates.contains(date)) {
				throw new BusinessException(ErrorCode.FORECAST_NOT_AVAILABLE);
			}
			DailyForecast forecast = date == null
				? forecastService.getTodayForecast(regionId)
				: forecastService.getFullDayForecast(regionId, date);
			model.addAttribute("forecast", forecast);
			model.addAttribute("precipitationAmount", PrecipitationAmounts.dailyTotal(forecast.hourly()));
			model.addAttribute("dateLabel", dateLabel(forecast.date()));
			// 좌우 화살표가 가리킬 날짜. 없으면 null → 버튼 비활성화
			int index = dates.indexOf(forecast.date());
			model.addAttribute("prevDate", index > 0 ? dates.get(index - 1) : null);
			model.addAttribute("nextDate", index >= 0 && index < dates.size() - 1 ? dates.get(index + 1) : null);
		} catch (BusinessException e) {
			// 화면에서는 에러 페이지 대신 안내 문구로 보여준다
			model.addAttribute("errorMessage", e.getDetail());
		}
	}

	/**
	 * 시간별 표 (미리보기 화면에만). 첫 날짜(오늘)를 보고 있으면 지금부터 24시간, 다른 날이면 그날 0~23시.
	 * 요약이 실패했으면 같은 이유로 실패하므로 다시 조회하지 않는다.
	 */
	private void addHourly(Long regionId, Model model) {
		if (!(model.getAttribute("forecast") instanceof DailyForecast forecast)) {
			return;
		}
		model.addAttribute("today", LocalDate.now(clock));
		if (model.getAttribute("prevDate") != null) {
			model.addAttribute("hourlyTitle", "시간별 예보");
			model.addAttribute("hours", forecast.hourly());
			return;
		}
		try {
			model.addAttribute("hours", forecastService.getNext24Hours(regionId).hourly());
			model.addAttribute("hourlyTitle", "앞으로 24시간 예보");
		} catch (BusinessException e) {
			model.addAttribute("errorMessage", e.getDetail());
		}
	}

	/** "오늘 12월 12일 (토)", "내일 ...", "모레 ...", 그 뒤는 날짜만 */
	private String dateLabel(LocalDate date) {
		String prefix = switch ((int) ChronoUnit.DAYS.between(LocalDate.now(clock), date)) {
			case 0 -> "오늘 ";
			case 1 -> "내일 ";
			case 2 -> "모레 ";
			default -> "";
		};
		return prefix + MONTH_DAY.format(date);
	}
}
