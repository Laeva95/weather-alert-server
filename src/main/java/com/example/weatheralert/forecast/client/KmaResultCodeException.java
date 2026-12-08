package com.example.weatheralert.forecast.client;

import lombok.Getter;

/**
 * HTTP 200이지만 response.header.resultCode가 "00"이 아닌 경우 (재시도하지 않음).
 * 예) 03 NO_DATA(아직 발표 전), 10 잘못된 파라미터, 22 일일 호출 한도 초과
 */
@Getter
public class KmaResultCodeException extends KmaApiException {

	private final String resultCode;
	private final String resultMsg;

	public KmaResultCodeException(String resultCode, String resultMsg) {
		super("resultCode=%s, resultMsg=%s".formatted(resultCode, resultMsg), null);
		this.resultCode = resultCode;
		this.resultMsg = resultMsg;
	}
}
