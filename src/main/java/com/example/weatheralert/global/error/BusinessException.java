package com.example.weatheralert.global.error;

import java.util.Map;
import lombok.Getter;

/**
 * 서비스 계층에서 던지는 예외의 부모.
 * <ul>
 *   <li>{@code detail}: 사용자(앱/화면)에게 보여줄 메시지</li>
 *   <li>{@code getMessage()}: 로그용 메시지 (내부 정보 포함 가능, 응답에 노출하지 않음)</li>
 * </ul>
 */
@Getter
public class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;
	private final String detail;

	public BusinessException(ErrorCode errorCode) {
		this(errorCode, errorCode.getMessage());
	}

	public BusinessException(ErrorCode errorCode, String detail) {
		super(detail);
		this.errorCode = errorCode;
		this.detail = detail;
	}

	/** 앱이 쓸 추가 정보 (ProblemDetail에 필드로 붙는다). 예: 중복 알림의 기존 id */
	public Map<String, Object> getProperties() {
		return Map.of();
	}

	/** 사용자 메시지와 로그 메시지를 분리할 때 사용 (예: 외부 API 오류) */
	protected BusinessException(ErrorCode errorCode, String detail, String logMessage, Throwable cause) {
		super(logMessage, cause);
		this.errorCode = errorCode;
		this.detail = detail;
	}
}
