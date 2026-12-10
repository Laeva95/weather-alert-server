package com.example.weatheralert.forecast.service;

import com.example.weatheralert.forecast.dto.HourlyForecast;
import java.util.List;
import java.util.Locale;

/**
 * 하루 강수량 표시. 알림 메시지의 예보 요약과 등록 화면 예보 카드가 같이 쓴다 (조건 판정에는 쓰지 않음).
 *
 * <p>단기예보 PCP는 1시간 강수량이고 "강수없음", "1mm 미만", "3.0mm", "30.0~50.0mm", "50.0mm 이상" 같은 문자열이다.
 * 일반 날씨 서비스처럼 하루 누적(시간별 합계)으로 보여 준다. 시간별 하한값(mm)을 더하므로
 * 범위/이상 값이 섞이면 실제로는 더 많을 수 있어 "이상"을 붙인다.
 */
public final class PrecipitationAmounts {

	private PrecipitationAmounts() {
	}

	/**
	 * 하루 누적 강수량 문구.
	 * <ul>
	 *   <li>강수량 정보가 하나도 없으면 null (표시 안 함)</li>
	 *   <li>모두 "강수없음" → "없음"</li>
	 *   <li>"1mm 미만"만 있음 → "1mm 미만"</li>
	 *   <li>그 외 → "약 4mm" 또는 "80mm 이상"</li>
	 * </ul>
	 */
	public static String dailyTotal(List<HourlyForecast> hourly) {
		List<HourlyForecast> known = hourly == null ? List.of()
			: hourly.stream().filter(h -> h.precipitationMm() != null).toList();
		if (known.isEmpty()) {
			return null;
		}
		double total = known.stream().mapToDouble(HourlyForecast::precipitationMm).sum();
		boolean lowerBound = known.stream().anyMatch(h -> contains(h, "~") || contains(h, "이상"));
		if (total == 0) {
			return known.stream().anyMatch(h -> contains(h, "미만")) ? "1mm 미만" : "없음";
		}
		String mm = total == Math.floor(total) ? String.valueOf((long) total)
			: String.format(Locale.ROOT, "%.1f", total);
		return lowerBound ? mm + "mm 이상" : "약 " + mm + "mm";
	}

	private static boolean contains(HourlyForecast h, String text) {
		return h.precipitation() != null && h.precipitation().contains(text);
	}
}
