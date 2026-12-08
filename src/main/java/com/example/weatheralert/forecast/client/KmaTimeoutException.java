package com.example.weatheralert.forecast.client;

/** 연결/응답 타임아웃 등 네트워크 I/O 실패 (일시적 오류, 재시도). */
public class KmaTimeoutException extends KmaTransientException {

	public KmaTimeoutException(Throwable cause) {
		super("타임아웃 또는 연결 실패: " + cause.getMessage(), cause);
	}
}
