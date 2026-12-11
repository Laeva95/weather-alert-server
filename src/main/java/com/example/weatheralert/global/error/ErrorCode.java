package com.example.weatheralert.global.error;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

/**
 * API 에러 코드. ProblemDetail의 code 필드로 내려가며, 앱은 이 값으로 분기한다.
 * message는 사용자에게 그대로 보여줘도 되는 문장으로 쓴다.
 */
@Getter
public enum ErrorCode {

	// 공통
	INVALID_INPUT(HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
	NOT_FOUND(HttpStatus.NOT_FOUND, "요청한 리소스를 찾을 수 없습니다."),
	METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "지원하지 않는 요청 방식입니다."),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버 내부 오류가 발생했습니다."),
	TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요."),

	// 인증 (API)
	UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."),
	INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "인증 정보가 올바르지 않습니다. 다시 로그인해 주세요."),
	TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "인증이 만료되었습니다. 토큰을 재발급해 주세요."),
	INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "이메일 또는 비밀번호가 올바르지 않습니다."),
	INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "로그인이 만료되었습니다. 다시 로그인해 주세요."),
	ACCESS_DENIED(HttpStatus.FORBIDDEN, "접근 권한이 없습니다."),

	// 회원
	DUPLICATE_EMAIL(HttpStatus.CONFLICT, "이미 가입된 이메일입니다."),
	MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),
	EMAIL_NOT_VERIFIED(HttpStatus.FORBIDDEN, "이메일 인증을 완료해야 이메일 알림을 받을 수 있습니다."),
	EMAIL_ALREADY_VERIFIED(HttpStatus.CONFLICT, "이미 인증된 이메일입니다."),
	INVALID_VERIFICATION_TOKEN(HttpStatus.BAD_REQUEST, "인증 링크가 올바르지 않거나 이미 사용되었습니다."),
	VERIFICATION_TOKEN_EXPIRED(HttpStatus.BAD_REQUEST, "인증 링크가 만료되었습니다. 인증 메일을 다시 받아 주세요."),
	VERIFICATION_EMAIL_TOO_FREQUENT(HttpStatus.TOO_MANY_REQUESTS, "인증 메일은 1분에 한 번만 보낼 수 있습니다. 잠시 후 다시 시도해 주세요."),
	VERIFICATION_EMAIL_SEND_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "인증 메일을 보내지 못했습니다. 잠시 후 다시 시도해 주세요."),

	// 알림 구독
	SUBSCRIPTION_NOT_FOUND(HttpStatus.NOT_FOUND, "알림을 찾을 수 없습니다."),
	SUBSCRIPTION_CONDITION_REQUIRED(HttpStatus.BAD_REQUEST, "알림 조건을 하나 이상 입력해 주세요."),
	CHANNEL_NOT_SUPPORTED(HttpStatus.BAD_REQUEST, "선택할 수 없는 알림 채널입니다."),
	DUPLICATE_SUBSCRIPTION(HttpStatus.CONFLICT, "같은 지역, 같은 시각, 같은 채널의 알림이 이미 있습니다. 기존 알림에 조건을 추가해 주세요."),

	// 지역
	REGION_NOT_FOUND(HttpStatus.NOT_FOUND, "지역을 찾을 수 없습니다."),

	// 예보
	FORECAST_NOT_AVAILABLE(HttpStatus.NOT_FOUND, "해당 날짜의 예보가 아직 없습니다."),
	WEATHER_API_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "날씨 정보를 일시적으로 가져올 수 없습니다. 잠시 후 다시 시도해 주세요.");

	private final HttpStatus status;
	private final String message;

	ErrorCode(HttpStatus status, String message) {
		this.status = status;
		this.message = message;
	}

	/** 스프링 MVC 기본 예외(파라미터 누락 등)를 HTTP 상태로 대표 코드에 매핑 */
	public static ErrorCode fromStatus(HttpStatusCode status) {
		return switch (status.value()) {
			case 404 -> NOT_FOUND;
			case 405 -> METHOD_NOT_ALLOWED;
			default -> status.is5xxServerError() ? INTERNAL_ERROR : INVALID_INPUT;
		};
	}
}
