package com.example.weatheralert.forecast.dto;

import java.util.Arrays;
import lombok.Getter;

/** 하늘상태(SKY) 코드: 1 맑음, 3 구름많음, 4 흐림 */
@Getter
public enum SkyCondition {

	CLEAR("1", "맑음"),
	MOSTLY_CLOUDY("3", "구름많음"),
	CLOUDY("4", "흐림"),
	UNKNOWN("", "알 수 없음");

	private final String code;
	private final String label;

	SkyCondition(String code, String label) {
		this.code = code;
		this.label = label;
	}

	public static SkyCondition fromCode(String code) {
		return Arrays.stream(values())
			.filter(sky -> sky != UNKNOWN && sky.code.equals(code))
			.findFirst()
			.orElse(UNKNOWN);
	}
}
