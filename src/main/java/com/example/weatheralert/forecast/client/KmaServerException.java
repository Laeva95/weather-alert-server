package com.example.weatheralert.forecast.client;

import lombok.Getter;

/** 기상청 서버 5xx 응답 (일시적 오류, 재시도). */
@Getter
public class KmaServerException extends KmaTransientException {

	private final int statusCode;

	public KmaServerException(int statusCode) {
		super("서버 오류 HTTP " + statusCode, null);
		this.statusCode = statusCode;
	}
}
