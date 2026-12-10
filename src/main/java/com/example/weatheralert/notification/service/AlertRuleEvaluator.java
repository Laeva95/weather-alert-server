package com.example.weatheralert.notification.service;

import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.dto.HourlyForecast;
import com.example.weatheralert.notification.dto.AlertCondition;
import com.example.weatheralert.notification.dto.AlertDecision;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * 예보 + 조건 → 알림 여부와 메시지. 외부 의존성이 없는 순수 로직이라 단위 테스트로 꼼꼼히 검증한다.
 *
 * <p>조건은 "하나라도" 맞으면 발송한다 (OR).
 * <ul>
 *   <li>강수확률: 하루 최대 강수확률 ≥ 기준</li>
 *   <li>최저기온: 최저기온 ≤ 기준</li>
 *   <li>최고기온: 최고기온 ≥ 기준</li>
 * </ul>
 * 예보 값이 없으면(null) 그 조건은 맞지 않은 것으로 본다.
 */
@Component
public class AlertRuleEvaluator {

	public AlertDecision evaluate(AlertCondition condition, String regionName, DailyForecast forecast,
		LocalDate today) {
		List<String> reasons = new ArrayList<>();
		List<String> lines = new ArrayList<>();

		Integer pop = forecast.maxPrecipitationProbability();
		if (condition.rainProbabilityThreshold() != null && pop != null
			&& pop >= condition.rainProbabilityThreshold()) {
			String reason = "강수확률 최대 %d%% (기준 %d%% 이상)".formatted(pop, condition.rainProbabilityThreshold());
			reasons.add(reason);
			String what = forecast.precipitationType().hasPrecipitation()
				? forecast.precipitationType().getLabel() + " 예보가 있어요. "
				: "";
			lines.add("• " + reason + " — " + what + "우산을 챙기세요.");
		}

		Double min = forecast.minTemperature();
		if (condition.minTempBelow() != null && min != null && min <= condition.minTempBelow()) {
			String reason = "최저기온 %s (기준 %d℃ 이하)".formatted(temp(min), condition.minTempBelow());
			reasons.add(reason);
			lines.add("• " + reason + " — 따뜻하게 입으세요.");
		}

		Double max = forecast.maxTemperature();
		if (condition.maxTempAbove() != null && max != null && max >= condition.maxTempAbove()) {
			String reason = "최고기온 %s (기준 %d℃ 이상)".formatted(temp(max), condition.maxTempAbove());
			reasons.add(reason);
			lines.add("• " + reason + " — 더위에 주의하세요.");
		}

		String day = dayLabel(forecast.date(), today);
		String title = "[날씨 알림] %s %s".formatted(day, regionName);
		String body = """
			%s %s 날씨 알림입니다.

			%s

			예보 요약: %s
			""".formatted(day, regionName, String.join("\n", lines), summary(forecast)).strip();
		String detail = String.join("\n", lines) + "\n예보 요약: " + summary(forecast);
		return new AlertDecision(!reasons.isEmpty(), title, body, List.copyOf(reasons), day, detail);
	}

	/** "오늘(12/10 수)" / "내일(12/11 목)" / 그 외 "12/12 금" */
	static String dayLabel(LocalDate date, LocalDate today) {
		String md = "%d/%d %s".formatted(date.getMonthValue(), date.getDayOfMonth(),
			date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.KOREAN));
		if (date.equals(today)) {
			return "오늘(" + md + ")";
		}
		if (date.equals(today.plusDays(1))) {
			return "내일(" + md + ")";
		}
		return md;
	}

	static String summary(DailyForecast f) {
		String precipitation = f.precipitationType().hasPrecipitation() ? " · " + f.precipitationType().getLabel() : "";
		String amount = precipitationAmount(f.hourly());
		return "%s%s · 최저 %s / 최고 %s · 강수확률 최대 %s%s".formatted(
			f.sky().getLabel(), precipitation, temp(f.minTemperature()), temp(f.maxTemperature()),
			f.maxPrecipitationProbability() == null ? "-" : f.maxPrecipitationProbability() + "%",
			amount == null ? "" : " · " + amount);
	}

	/**
	 * 하루 강수량 표시 (요약 전용, 조건 판정에는 쓰지 않음).
	 * 단기예보 PCP는 1시간 강수량이고 "강수없음", "1mm 미만", "3.0mm", "30.0~50.0mm", "50.0mm 이상" 같은 문자열이다.
	 * 시간별 하한값(mm)을 더하고, 범위/이상 값이 섞이면 실제로는 더 많을 수 있으므로 "이상"을 붙인다.
	 * <ul>
	 *   <li>강수량 정보가 하나도 없으면 null (표시 안 함)</li>
	 *   <li>모두 "강수없음" → "강수량 없음"</li>
	 *   <li>"1mm 미만"만 있음 → "강수량 1mm 미만"</li>
	 *   <li>그 외 → "강수량 약 4mm" 또는 "강수량 30mm 이상"</li>
	 * </ul>
	 */
	static String precipitationAmount(List<HourlyForecast> hourly) {
		List<HourlyForecast> known = hourly == null ? List.of()
			: hourly.stream().filter(h -> h.precipitationMm() != null).toList();
		if (known.isEmpty()) {
			return null;
		}
		double total = known.stream().mapToDouble(HourlyForecast::precipitationMm).sum();
		boolean lowerBound = known.stream()
			.anyMatch(h -> h.precipitation() != null
				&& (h.precipitation().contains("~") || h.precipitation().contains("이상")));
		boolean underOne = known.stream()
			.anyMatch(h -> h.precipitation() != null && h.precipitation().contains("미만"));
		if (total == 0) {
			return underOne ? "강수량 1mm 미만" : "강수량 없음";
		}
		String mm = total == Math.floor(total) ? String.valueOf((long) total) : String.format(Locale.ROOT, "%.1f", total);
		return lowerBound ? "강수량 " + mm + "mm 이상" : "강수량 약 " + mm + "mm";
	}

	/** -3.0 → "-3℃", 6.5 → "6.5℃", null → "-" */
	static String temp(Double value) {
		if (value == null) {
			return "-";
		}
		return (value == Math.rint(value) ? String.valueOf(value.longValue()) : String.valueOf(value)) + "℃";
	}
}
