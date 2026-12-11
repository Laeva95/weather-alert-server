package com.example.weatheralert.global.error;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * API(@RestController) 에러 응답을 ProblemDetail(RFC 9457) + code 필드로 통일한다.
 * 웹 화면(@Controller)에는 적용하지 않는다.
 *
 * <pre>
 * {
 *   "type": "about:blank", "title": "Service Unavailable", "status": 503,
 *   "detail": "날씨 정보를 일시적으로 가져올 수 없습니다. ...",
 *   "instance": "/api/v1/forecasts", "code": "WEATHER_API_UNAVAILABLE"
 * }
 * </pre>
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE) // 웹용 WebExceptionHandler보다 먼저 적용
@RestControllerAdvice(annotations = RestController.class)
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	public static final String CODE = "code";

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ProblemDetail> handleBusiness(BusinessException e, HttpServletRequest request) {
		ErrorCode code = e.getErrorCode();
		if (code.getStatus().is5xxServerError()) {
			log.warn("[{}] {}", code, e.getMessage(), e);
		} else {
			log.debug("[{}] {}", code, e.getMessage());
		}
		ResponseEntity<ProblemDetail> response = toResponse(code, e.getDetail(), request);
		e.getProperties().forEach(response.getBody()::setProperty);
		return response;
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ProblemDetail> handleUnexpected(Exception e, HttpServletRequest request) {
		log.error("처리되지 않은 예외", e);
		return toResponse(ErrorCode.INTERNAL_ERROR, ErrorCode.INTERNAL_ERROR.getMessage(), request);
	}

	/**
	 * @Valid 검증 실패: 어떤 칸이 왜 틀렸는지 errors 목록으로 알려 준다 (앱이 입력칸 아래에 표시).
	 * <pre>
	 * "errors": [ { "field": "email", "message": "이메일 형식이 올바르지 않습니다." } ]
	 * </pre>
	 * 여러 칸을 함께 보는 검증(예: 조건 하나 이상)은 field가 검증 메서드 이름(anyConditionPresent)이다.
	 */
	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
		HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(ErrorCode.INVALID_INPUT.getStatus(),
			ErrorCode.INVALID_INPUT.getMessage());
		if (request instanceof ServletWebRequest servletRequest) {
			problem.setInstance(URI.create(servletRequest.getRequest().getRequestURI()));
		}
		problem.setProperty(CODE, ErrorCode.INVALID_INPUT.name());
		problem.setProperty("errors", ex.getBindingResult().getFieldErrors().stream()
			.map(error -> Map.of("field", error.getField(), "message", String.valueOf(error.getDefaultMessage())))
			.toList());
		return ResponseEntity.badRequest().body(problem);
	}

	/** 스프링 MVC 기본 예외(파라미터 누락, 타입 불일치 등)에도 code를 붙인다. */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(
		Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
		ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
		if (response != null && response.getBody() instanceof ProblemDetail problem) {
			problem.setProperty(CODE, ErrorCode.fromStatus(statusCode).name());
		}
		return response;
	}

	private ResponseEntity<ProblemDetail> toResponse(ErrorCode code, String detail, HttpServletRequest request) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.getStatus(), detail);
		problem.setInstance(URI.create(request.getRequestURI()));
		problem.setProperty(CODE, code.name());
		return ResponseEntity.status(code.getStatus()).body(problem);
	}
}
