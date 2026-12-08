package com.example.weatheralert.forecast.client;

/** 서비스키(KMA_SERVICE_KEY)가 설정되지 않아 호출하지 않음. */
public class KmaNotConfiguredException extends KmaApiException {

	public KmaNotConfiguredException() {
		super("서비스키(KMA_SERVICE_KEY)가 설정되지 않았습니다.", null);
	}
}
