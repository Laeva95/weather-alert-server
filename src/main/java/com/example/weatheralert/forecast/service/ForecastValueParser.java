package com.example.weatheralert.forecast.service;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 기상청 fcstValue 문자열 파서. 숫자로 바로 파싱하면 안 되는 값이 섞여 있다.
 * <ul>
 *   <li>PCP(강수량): "강수없음", "1mm 미만", "1.0mm", "30.0~50.0mm", "50.0mm 이상"</li>
 *   <li>결측값: +900 이상 / -900 이하 (예: -999)</li>
 * </ul>
 */
final class ForecastValueParser {

	private static final Pattern NUMBER = Pattern.compile("\\d+(\\.\\d+)?");
	private static final double MISSING_THRESHOLD = 900;

	private ForecastValueParser() {
	}

	/** 숫자 값(TMP, WSD 등). 비었거나 숫자가 아니거나 결측값이면 null */
	static Double parseNumber(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		try {
			double number = Double.parseDouble(value.strip());
			return Math.abs(number) >= MISSING_THRESHOLD ? null : number;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** 정수 값(POP, REH). */
	static Integer parseInteger(String value) {
		Double number = parseNumber(value);
		return number == null ? null : (int) Math.round(number);
	}

	/**
	 * 강수량(PCP)을 mm 하한값으로 변환.
	 * "강수없음" → 0.0, "1mm 미만" → 0.0, "1.0mm" → 1.0, "30.0~50.0mm" → 30.0, "50.0mm 이상" → 50.0
	 */
	static Double parsePrecipitationMm(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		String text = value.strip();
		if (text.equals("강수없음") || text.contains("미만")) {
			return 0.0;
		}
		Matcher matcher = NUMBER.matcher(text);
		return matcher.find() ? Double.parseDouble(matcher.group()) : null;
	}
}
