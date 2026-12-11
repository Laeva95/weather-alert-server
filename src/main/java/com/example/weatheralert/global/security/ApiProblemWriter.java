package com.example.weatheralert.global.security;

import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.global.error.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * 필터 단계(컨트롤러 밖)에서 나는 오류를 ProblemDetail JSON으로 쓴다.
 * 인증 실패(401), 권한 없음(403), 호출 횟수 초과(429)는 컨트롤러에 도달하기 전에 처리되어
 * {@code @RestControllerAdvice}가 잡지 못하므로, 같은 모양으로 직접 쓴다.
 */
@Component
@RequiredArgsConstructor
public class ApiProblemWriter {

	private final ObjectMapper objectMapper;

	public void write(HttpServletRequest request, HttpServletResponse response, ErrorCode code) throws IOException {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("type", "about:blank");
		body.put("title", code.getStatus().getReasonPhrase());
		body.put("status", code.getStatus().value());
		body.put("detail", code.getMessage());
		body.put("instance", request.getRequestURI());
		body.put(GlobalExceptionHandler.CODE, code.name());

		response.setStatus(code.getStatus().value());
		response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		objectMapper.writeValue(response.getOutputStream(), body);
	}
}
