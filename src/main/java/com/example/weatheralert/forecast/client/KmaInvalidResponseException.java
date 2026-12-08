package com.example.weatheralert.forecast.client;

/**
 * JSON이 아닌 응답(주로 인증 실패 시 XML), 파싱 불가, 4xx 응답 (재시도하지 않음).
 */
public class KmaInvalidResponseException extends KmaApiException {

	public KmaInvalidResponseException(String logMessage) {
		super(logMessage, null);
	}

	public KmaInvalidResponseException(String logMessage, Throwable cause) {
		super(logMessage, cause);
	}
}
