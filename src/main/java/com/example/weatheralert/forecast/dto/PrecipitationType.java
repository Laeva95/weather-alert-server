package com.example.weatheralert.forecast.dto;

import java.util.Arrays;
import lombok.Getter;

/** 강수형태(PTY) 코드. 단기예보: 0 없음, 1 비, 2 비/눈, 3 눈, 4 소나기 (5~7은 초단기예보용) */
@Getter
public enum PrecipitationType {

	NONE("0", "없음"),
	RAIN("1", "비"),
	RAIN_SNOW("2", "비/눈"),
	SNOW("3", "눈"),
	SHOWER("4", "소나기"),
	DRIZZLE("5", "빗방울"),
	DRIZZLE_SNOW("6", "빗방울눈날림"),
	SNOW_FLURRY("7", "눈날림"),
	UNKNOWN("", "알 수 없음");

	private final String code;
	private final String label;

	PrecipitationType(String code, String label) {
		this.code = code;
		this.label = label;
	}

	public static PrecipitationType fromCode(String code) {
		return Arrays.stream(values())
			.filter(type -> type != UNKNOWN && type.code.equals(code))
			.findFirst()
			.orElse(UNKNOWN);
	}

	public boolean hasPrecipitation() {
		return this != NONE && this != UNKNOWN;
	}
}
