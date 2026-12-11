package com.example.weatheralert.global.ratelimit;

import static com.example.weatheralert.support.ApiTestSupport.bearer;
import static com.example.weatheralert.support.ApiTestSupport.json;
import static com.example.weatheralert.support.ApiTestSupport.login;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.support.MutableClock;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 호출 횟수 제한. 확인하기 쉽게 작은 값으로 바꾼다 (인증 API 1분 3번, 그 외 1분 5번).
 * 버킷은 테스트끼리 공유되므로 테스트마다 다른 IP를 쓴다.
 */
@SpringBootTest(properties = {
	"rate-limit.auth.capacity=3", "rate-limit.auth.period=1m",
	"rate-limit.general.capacity=5", "rate-limit.general.period=1m"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(RateLimitTest.TestClockConfig.class)
class RateLimitTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 9, 0);
	private static final String WRONG_LOGIN = """
		{"email": "me@example.com", "password": "wrong-password"}""";

	@TestConfiguration
	static class TestClockConfig {

		@Bean
		@Primary
		MutableClock testClock() {
			return new MutableClock(NOW);
		}
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MutableClock clock;

	@Autowired
	private MemberService memberService;

	@BeforeEach
	void setUp() {
		clock.set(NOW);
	}

	private static MockHttpServletRequestBuilder from(MockHttpServletRequestBuilder request, String ip) {
		return request.with(r -> {
			r.setRemoteAddr(ip);
			return r;
		});
	}

	@Test
	@DisplayName("로그인은 IP당 3번 → 4번째 429(Retry-After) → 20초 뒤(토큰 1개 충전) 다시 가능")
	void 로그인_제한() throws Exception {
		for (int remaining = 2; remaining >= 0; remaining--) {
			mockMvc.perform(from(json(post("/api/v1/auth/login"), WRONG_LOGIN), "10.0.0.1"))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string("X-RateLimit-Limit", "3"))
				.andExpect(header().string("X-RateLimit-Remaining", String.valueOf(remaining)));
		}
		mockMvc.perform(from(json(post("/api/v1/auth/login"), WRONG_LOGIN), "10.0.0.1"))
			.andExpect(status().isTooManyRequests())
			.andExpect(header().string("Retry-After", "20"))
			.andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"));

		// 다른 IP는 영향 없음
		mockMvc.perform(from(json(post("/api/v1/auth/login"), WRONG_LOGIN), "10.0.0.2"))
			.andExpect(status().isUnauthorized());

		clock.set(NOW.plusSeconds(20));
		mockMvc.perform(from(json(post("/api/v1/auth/login"), WRONG_LOGIN), "10.0.0.1"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	@DisplayName("공개 API는 로그인 없이 IP당 5번")
	void 공개_API_제한() throws Exception {
		for (int i = 0; i < 5; i++) {
			mockMvc.perform(from(get("/api/v1/regions"), "10.0.1.1")).andExpect(status().isOk());
		}
		mockMvc.perform(from(get("/api/v1/regions"), "10.0.1.1")).andExpect(status().isTooManyRequests());
	}

	@Test
	@DisplayName("로그인한 회원은 IP가 아니라 회원마다 센다 (같은 IP의 다른 회원은 영향 없음)")
	void 회원별_제한() throws Exception {
		memberService.signup("a@example.com", "password123", "에이");
		memberService.signup("b@example.com", "password123", "비비");
		String a = login(mockMvc, "a@example.com", "password123").accessToken();
		String b = login(mockMvc, "b@example.com", "password123").accessToken();

		for (int i = 0; i < 5; i++) {
			mockMvc.perform(from(bearer(get("/api/v1/members/me"), a), "10.0.2.1")).andExpect(status().isOk());
		}
		mockMvc.perform(from(bearer(get("/api/v1/members/me"), a), "10.0.2.1")).andExpect(status().isTooManyRequests());
		// IP를 바꿔도 같은 회원이면 막힘
		mockMvc.perform(from(bearer(get("/api/v1/members/me"), a), "10.0.2.9")).andExpect(status().isTooManyRequests());
		// 같은 IP의 다른 회원은 가능
		mockMvc.perform(from(bearer(get("/api/v1/members/me"), b), "10.0.2.1")).andExpect(status().isOk());
	}

	@Test
	@DisplayName("웹 화면에는 적용하지 않는다")
	void 웹은_제외() throws Exception {
		for (int i = 0; i < 10; i++) {
			mockMvc.perform(from(get("/"), "10.0.3.1")).andExpect(status().isOk());
		}
	}
}
