package com.example.weatheralert.forecast.client;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** 기상청 예보 발표 시각 (base_date + base_time). */
public record BaseDateTime(LocalDate date, LocalTime time) {

	private static final DateTimeFormatter DATE = DateTimeFormatter.BASIC_ISO_DATE; // yyyyMMdd
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HHmm");

	/** API 파라미터 base_date (yyyyMMdd) */
	public String baseDate() {
		return date.format(DATE);
	}

	/** API 파라미터 base_time (HHmm) */
	public String baseTime() {
		return time.format(TIME);
	}

	public LocalDateTime toLocalDateTime() {
		return LocalDateTime.of(date, time);
	}
}
