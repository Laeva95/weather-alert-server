package com.example.weatheralert.member.api;

import static com.example.weatheralert.support.ApiTestSupport.bearer;
import static com.example.weatheralert.support.ApiTestSupport.json;
import static com.example.weatheralert.support.ApiTestSupport.login;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.weatheralert.member.service.MemberService;
import com.example.weatheralert.support.ApiTestSupport.Tokens;
import com.example.weatheralert.support.MutableClock;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 앱 인증: 가입/로그인/토큰 검증/만료/재발급(rotation)/로그아웃, 그리고 웹 세션과의 분리 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@Import(AuthApiTest.TestClockConfig.class)
class AuthApiTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 11, 9, 0);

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
		memberService.signup("me@example.com", "password123", "나");
	}

	private String refreshBody(String refreshToken) {
		return """
			{"refreshToken": "%s"}""".formatted(refreshToken);
	}

	@Test
	@DisplayName("가입(201) → 로그인 → Bearer 토큰으로 내 정보")
	void 가입_로그인_내정보() throws Exception {
		mockMvc.perform(json(post("/api/v1/auth/signup"), """
				{"email": "New@Example.com", "password": "password123", "nickname": "새회원"}"""))
			.andExpect(status().isCreated())
			.andExpect(header().string("Location", "/api/v1/members/me"))
			.andExpect(jsonPath("$.email").value("new@example.com"))
			.andExpect(jsonPath("$.emailVerified").value(false))
			.andExpect(jsonPath("$.password").doesNotExist());

		Tokens tokens = login(mockMvc, "new@example.com", "password123");

		mockMvc.perform(bearer(get("/api/v1/members/me"), tokens.accessToken()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.email").value("new@example.com"))
			.andExpect(jsonPath("$.nickname").value("새회원"));
	}

	@Test
	@DisplayName("로그인 응답: Bearer, 30분/14일 만료 시각 (ISO-8601)")
	void 로그인_응답() throws Exception {
		mockMvc.perform(json(post("/api/v1/auth/login"), """
				{"email": "me@example.com", "password": "password123"}"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.tokenType").value("Bearer"))
			.andExpect(jsonPath("$.accessToken").isString())
			.andExpect(jsonPath("$.accessTokenExpiresAt").value("2026-12-11T00:30:00Z"))
			.andExpect(jsonPath("$.refreshTokenExpiresAt").value("2026-12-25T00:00:00Z"));
	}

	@Nested
	@DisplayName("실패 응답 (ProblemDetail + code)")
	class Failures {

		@Test
		@DisplayName("비밀번호가 틀리거나 없는 이메일이면 같은 401 INVALID_CREDENTIALS")
		void 로그인_실패() throws Exception {
			for (String body : new String[] {
				"""
					{"email": "me@example.com", "password": "wrong-password"}""",
				"""
					{"email": "nobody@example.com", "password": "password123"}"""}) {
				mockMvc.perform(json(post("/api/v1/auth/login"), body))
					.andExpect(status().isUnauthorized())
					.andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
					.andExpect(jsonPath("$.detail").value("이메일 또는 비밀번호가 올바르지 않습니다."));
			}
		}

		@Test
		@DisplayName("입력값 오류는 400 INVALID_INPUT + 칸별 errors")
		void 검증_오류() throws Exception {
			mockMvc.perform(json(post("/api/v1/auth/signup"), """
					{"email": "not-an-email", "password": "short", "nickname": "나"}"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.errors.length()").value(3))
				.andExpect(jsonPath("$.errors[?(@.field == 'email')].message").value("이메일 형식이 올바르지 않습니다."));
		}

		@Test
		@DisplayName("이미 가입된 이메일은 409 DUPLICATE_EMAIL")
		void 중복_가입() throws Exception {
			mockMvc.perform(json(post("/api/v1/auth/signup"), """
					{"email": "ME@example.com", "password": "password123", "nickname": "또나"}"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
		}

		@Test
		@DisplayName("토큰 없이 401 UNAUTHORIZED (로그인 페이지로 리다이렉트하지 않음)")
		void 토큰_없음() throws Exception {
			mockMvc.perform(get("/api/v1/members/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string("WWW-Authenticate", "Bearer"))
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
				.andExpect(jsonPath("$.instance").value("/api/v1/members/me"));
		}

		@Test
		@DisplayName("위조/손상된 토큰은 401 INVALID_TOKEN")
		void 잘못된_토큰() throws Exception {
			Tokens tokens = login(mockMvc, "me@example.com", "password123");
			String tampered = tokens.accessToken().substring(0, tokens.accessToken().length() - 2) + "xx";

			mockMvc.perform(bearer(get("/api/v1/members/me"), tampered))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
			mockMvc.perform(bearer(get("/api/v1/members/me"), "not.a.jwt"))
				.andExpect(jsonPath("$.code").value("INVALID_TOKEN"));
		}
	}

	@Nested
	@DisplayName("만료와 재발급")
	class Refresh {

		@Test
		@DisplayName("30분 지나면 401 TOKEN_EXPIRED → 재발급한 토큰으로 다시 호출 가능")
		void 만료_재발급() throws Exception {
			Tokens tokens = login(mockMvc, "me@example.com", "password123");

			clock.set(NOW.plusMinutes(29));
			mockMvc.perform(bearer(get("/api/v1/members/me"), tokens.accessToken())).andExpect(status().isOk());

			clock.set(NOW.plusMinutes(30).plusSeconds(1));
			mockMvc.perform(bearer(get("/api/v1/members/me"), tokens.accessToken()))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));

			// 앱이 만료된 Access Token을 헤더에 그대로 붙여 보내도 재발급은 된다
			String body = mockMvc.perform(bearer(json(post("/api/v1/auth/refresh"), refreshBody(tokens.refreshToken())),
					tokens.accessToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.refreshToken").value(not(tokens.refreshToken())))
				.andReturn().getResponse().getContentAsString();
			String newAccess = com.jayway.jsonpath.JsonPath.read(body, "$.accessToken");

			mockMvc.perform(bearer(get("/api/v1/members/me"), newAccess)).andExpect(status().isOk());
		}

		@Test
		@DisplayName("한 번 쓴 Refresh Token은 다시 쓸 수 없다 (rotation)")
		void 재사용_불가() throws Exception {
			Tokens tokens = login(mockMvc, "me@example.com", "password123");

			mockMvc.perform(json(post("/api/v1/auth/refresh"), refreshBody(tokens.refreshToken())))
				.andExpect(status().isOk());
			mockMvc.perform(json(post("/api/v1/auth/refresh"), refreshBody(tokens.refreshToken())))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
		}

		@Test
		@DisplayName("Refresh Token도 14일이 지나면 다시 로그인")
		void 리프레시_만료() throws Exception {
			Tokens tokens = login(mockMvc, "me@example.com", "password123");

			clock.set(NOW.plusDays(14));
			mockMvc.perform(json(post("/api/v1/auth/refresh"), refreshBody(tokens.refreshToken())))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
		}

		@Test
		@DisplayName("로그아웃하면 그 Refresh Token은 폐기, 로그아웃을 다시 해도 204")
		void 로그아웃() throws Exception {
			Tokens tokens = login(mockMvc, "me@example.com", "password123");

			mockMvc.perform(json(post("/api/v1/auth/logout"), refreshBody(tokens.refreshToken())))
				.andExpect(status().isNoContent());
			mockMvc.perform(json(post("/api/v1/auth/refresh"), refreshBody(tokens.refreshToken())))
				.andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
			mockMvc.perform(json(post("/api/v1/auth/logout"), refreshBody(tokens.refreshToken())))
				.andExpect(status().isNoContent());
		}

		@Test
		@DisplayName("기기마다 로그인하면 Refresh Token이 따로 (한 기기 로그아웃이 다른 기기에 영향 없음)")
		void 여러_기기() throws Exception {
			Tokens phone = login(mockMvc, "me@example.com", "password123");
			Tokens tablet = login(mockMvc, "me@example.com", "password123");

			mockMvc.perform(json(post("/api/v1/auth/logout"), refreshBody(phone.refreshToken())));
			mockMvc.perform(json(post("/api/v1/auth/refresh"), refreshBody(tablet.refreshToken())))
				.andExpect(status().isOk());
		}
	}

	@Nested
	@DisplayName("웹 세션과 API 토큰은 서로 섞이지 않는다")
	class WebAndApi {

		@Test
		@DisplayName("웹 폼 로그인은 그대로 동작하고, 그 세션으로 API를 부르면 401")
		void 웹_세션() throws Exception {
			MockHttpSession session = (MockHttpSession) mockMvc.perform(post("/login").with(csrf())
					.param("email", "me@example.com").param("password", "password123"))
				.andExpect(redirectedUrl("/"))
				.andReturn().getRequest().getSession();

			mockMvc.perform(get("/members/me").session(session)).andExpect(status().isOk());
			mockMvc.perform(get("/api/v1/members/me").session(session))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		}

		@Test
		@DisplayName("JWT로 웹 화면을 열 수는 없다 (로그인 화면으로)")
		void 토큰으로_웹() throws Exception {
			Tokens tokens = login(mockMvc, "me@example.com", "password123");
			mockMvc.perform(bearer(get("/members/me"), tokens.accessToken()))
				.andExpect(redirectedUrl("/login"));
		}
	}
}
