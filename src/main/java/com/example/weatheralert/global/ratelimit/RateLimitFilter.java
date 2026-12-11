package com.example.weatheralert.global.ratelimit;

import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.global.security.ApiProblemWriter;
import com.example.weatheralert.global.security.MemberUserDetails;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * /api/** 호출 횟수 제한. 초과하면 429 + Retry-After(초) + ProblemDetail(code: TOO_MANY_REQUESTS).
 * <ul>
 *   <li>/api/v1/auth/** : IP마다 (로그인 비밀번호 무차별 대입 방지)</li>
 *   <li>그 외 : 로그인 회원은 회원마다, 아니면 IP마다</li>
 * </ul>
 * 응답 헤더 X-RateLimit-Limit / X-RateLimit-Remaining 으로 남은 횟수를 알려 준다.
 *
 * <p>버킷은 이 서버의 메모리(Caffeine)에 둔다. 서버가 여러 대면 서버마다 따로 세므로,
 * 그때는 Redis 같은 공용 저장소를 쓰는 방식(예: Bucket4j + Redis)으로 바꾼다.
 *
 * <p>{@code @Component}로 등록하지 않는다. 필터 빈은 스프링 부트가 모든 요청에 자동 등록해 버리므로,
 * API 보안 체인 안에서만 동작하도록 SecurityConfig에서 직접 만들어 넣는다.
 * JWT 인증 필터 뒤에 두어 "누가 보냈는지(회원 id)"를 알 수 있게 한다.
 */
@Slf4j
public class RateLimitFilter extends OncePerRequestFilter {

	private static final String AUTH_PATH = "/api/v1/auth/";

	private final RateLimitProperties properties;
	private final ApiProblemWriter problemWriter;
	private final Clock clock;
	/** 키(예: "member:1", "ip:127.0.0.1") → 버킷. 한동안 안 쓰인 버킷은 자동으로 지워진다 */
	private final Cache<String, TokenBucket> buckets;

	public RateLimitFilter(RateLimitProperties properties, ApiProblemWriter problemWriter, Clock clock) {
		this.properties = properties;
		this.problemWriter = problemWriter;
		this.clock = clock;
		Duration longest = properties.auth().period().compareTo(properties.general().period()) > 0
			? properties.auth().period() : properties.general().period();
		this.buckets = Caffeine.newBuilder()
			.maximumSize(100_000)
			.expireAfterAccess(longest.multipliedBy(2))
			.build();
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !properties.enabled();
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
		throws ServletException, IOException {
		boolean authPath = request.getRequestURI().startsWith(AUTH_PATH);
		RateLimitProperties.Policy policy = authPath ? properties.auth() : properties.general();
		String key = (authPath ? "auth:" : "") + clientKey(request, authPath);

		long now = clock.millis();
		TokenBucket.Result result = buckets.get(key, k -> new TokenBucket(policy, now)).tryConsume(now);

		response.setHeader("X-RateLimit-Limit", String.valueOf(result.limit()));
		response.setHeader("X-RateLimit-Remaining", String.valueOf(result.remaining()));
		if (!result.allowed()) {
			log.warn("[호출 제한] {} {} ({}초 뒤 다시 가능)", key, request.getRequestURI(), result.retryAfterSeconds());
			response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(result.retryAfterSeconds()));
			problemWriter.write(request, response, ErrorCode.TOO_MANY_REQUESTS);
			return;
		}
		chain.doFilter(request, response);
	}

	private static String clientKey(HttpServletRequest request, boolean authPath) {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (!authPath && auth != null && auth.getPrincipal() instanceof MemberUserDetails member) {
			return "member:" + member.getId();
		}
		// 프록시(Nginx 등) 뒤에 배포하면 server.forward-headers-strategy 설정으로 실제 클라이언트 IP가 들어오게 한다
		return "ip:" + request.getRemoteAddr();
	}
}
