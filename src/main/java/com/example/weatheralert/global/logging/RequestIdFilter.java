package com.example.weatheralert.global.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 요청마다 ID를 정해서 MDC에 넣고, 응답 헤더 X-Request-Id로도 돌려준다.
 *
 * <ul>
 *   <li>가장 먼저 실행(HIGHEST_PRECEDENCE): Security 필터의 로그(401 등)에도 ID가 찍히게</li>
 *   <li>요청에 X-Request-Id가 있으면 그대로 쓴다 (앱이나 프록시가 붙인 ID로 양쪽 로그를 이어 볼 수 있게).
 *       로그를 오염시키지 않도록 영문/숫자/하이픈 36자까지만 받는다</li>
 *   <li>앱에서 오류를 신고할 때 응답 헤더의 ID를 알려 주면 서버 로그에서 바로 찾을 수 있다</li>
 * </ul>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

	private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9-]{1,36}");

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
		throws ServletException, IOException {
		String incoming = request.getHeader(RequestIds.HEADER);
		String requestId = incoming != null && VALID_ID.matcher(incoming).matches() ? incoming : RequestIds.newId();
		MDC.put(RequestIds.MDC_KEY, requestId);
		response.setHeader(RequestIds.HEADER, requestId);
		try {
			chain.doFilter(request, response);
		} finally {
			// 스레드는 재사용되므로 꼭 지운다 (다음 요청에 이전 ID가 남지 않게)
			MDC.remove(RequestIds.MDC_KEY);
		}
	}
}
