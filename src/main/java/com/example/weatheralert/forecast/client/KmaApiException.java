package com.example.weatheralert.forecast.client;

import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;

/**
 * 기상청 API 오류의 부모. 사용자에게는 원인과 관계없이 "일시적으로 가져올 수 없음"(503)으로 보이고,
 * 원인별 상세는 로그 메시지에만 남긴다.
 */
public abstract class KmaApiException extends BusinessException {

	protected KmaApiException(String logMessage, Throwable cause) {
		super(ErrorCode.WEATHER_API_UNAVAILABLE, ErrorCode.WEATHER_API_UNAVAILABLE.getMessage(),
			"[기상청 API] " + logMessage, cause);
	}
}
