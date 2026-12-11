package com.example.weatheralert.global.error;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * /api/** 에서 <b>컨트롤러를 찾기 전에</b> 나는 오류(없는 경로 404, 지원하지 않는 메서드 405)를
 * 다른 API 오류와 같은 ProblemDetail + code로 응답한다.
 *
 * <p>GlobalExceptionHandler는 {@code @RestController}에서 난 예외에만 적용되는데,
 * 이 두 오류는 맞는 컨트롤러가 없어서 생기므로 거기에 잡히지 않고 스프링 부트 기본 오류 JSON
 * (code 없음, DevTools에서는 스택트레이스 포함)으로 나갔다.
 *
 * <p>웹 화면 경로는 다시 던져서 지금처럼 스프링 기본 처리(오류 페이지)를 따르게 한다.
 * {@code @ExceptionHandler}가 받은 예외를 그대로 다시 던지면 스프링이 다음 처리기로 넘긴다.
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class ApiFallbackExceptionHandler {

	private static final String API_PREFIX = "/api/";

	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<ProblemDetail> handleNotFound(NoResourceFoundException e, HttpServletRequest request)
		throws NoResourceFoundException {
		if (!isApi(request)) {
			throw e;
		}
		log.debug("[API] 없는 경로: {} {}", request.getMethod(), request.getRequestURI());
		return ResponseEntity.status(ErrorCode.NOT_FOUND.getStatus()).body(problem(ErrorCode.NOT_FOUND, request));
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ProblemDetail> handleMethodNotAllowed(HttpRequestMethodNotSupportedException e,
		HttpServletRequest request) throws HttpRequestMethodNotSupportedException {
		if (!isApi(request)) {
			throw e;
		}
		log.debug("[API] 지원하지 않는 메서드: {} {}", request.getMethod(), request.getRequestURI());
		ResponseEntity.BodyBuilder builder = ResponseEntity.status(ErrorCode.METHOD_NOT_ALLOWED.getStatus());
		Set<HttpMethod> allowed = e.getSupportedHttpMethods();
		if (allowed != null && !allowed.isEmpty()) {
			// 405 응답에는 쓸 수 있는 메서드 목록(Allow 헤더)을 함께 보낸다 (HTTP 규칙)
			builder.header(HttpHeaders.ALLOW, allowed.stream().map(HttpMethod::name).sorted()
				.reduce((a, b) -> a + ", " + b).orElse(""));
		}
		return builder.body(problem(ErrorCode.METHOD_NOT_ALLOWED, request));
	}

	private static boolean isApi(HttpServletRequest request) {
		return request.getRequestURI().startsWith(API_PREFIX);
	}

	private static ProblemDetail problem(ErrorCode code, HttpServletRequest request) {
		ProblemDetail problem = ProblemDetail.forStatusAndDetail(code.getStatus(), code.getMessage());
		problem.setInstance(URI.create(request.getRequestURI()));
		problem.setProperty(GlobalExceptionHandler.CODE, code.name());
		return problem;
	}
}
