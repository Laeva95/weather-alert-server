package com.example.weatheralert.forecast.client;

/** 잠시 뒤 다시 하면 성공할 수 있는 일시적 오류. @Retryable 재시도 대상은 이 타입뿐이다. */
public abstract class KmaTransientException extends KmaApiException {

	protected KmaTransientException(String logMessage, Throwable cause) {
		super(logMessage, cause);
	}
}
