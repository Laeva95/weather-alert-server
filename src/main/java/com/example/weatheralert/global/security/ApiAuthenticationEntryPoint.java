package com.example.weatheralert.global.security;

import com.example.weatheralert.global.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * API 인증 실패(401). 로그인 페이지로 보내지 않고 ProblemDetail로 응답한다.
 * 앱이 다음 행동을 정할 수 있게 code를 나눈다.
 * <ul>
 *   <li>UNAUTHORIZED: 토큰 없음 → 로그인 화면</li>
 *   <li>TOKEN_EXPIRED: Access Token 만료 → /auth/refresh 로 재발급 후 다시 요청</li>
 *   <li>INVALID_TOKEN: 위조/손상된 토큰 → 로그인 화면</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class ApiAuthenticationEntryPoint implements AuthenticationEntryPoint {

	private final ApiProblemWriter problemWriter;

	@Override
	public void commence(HttpServletRequest request, HttpServletResponse response,
		AuthenticationException authException) throws IOException {
		ErrorCode code = ErrorCode.UNAUTHORIZED;
		if (authException instanceof InvalidBearerTokenException) {
			String message = authException.getMessage();
			code = message != null && message.contains("expired") ? ErrorCode.TOKEN_EXPIRED : ErrorCode.INVALID_TOKEN;
		}
		// RFC 6750: Bearer 토큰 인증이 필요하다는 표시
		response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
		problemWriter.write(request, response, code);
	}
}
