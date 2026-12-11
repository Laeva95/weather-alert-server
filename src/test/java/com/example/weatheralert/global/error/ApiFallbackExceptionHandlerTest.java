package com.example.weatheralert.global.error;

import static com.example.weatheralert.support.ApiTestSupport.bearer;
import static com.example.weatheralert.support.ApiTestSupport.login;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.weatheralert.member.service.MemberService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** 컨트롤러를 찾기 전에 나는 404/405도 /api 에서는 ProblemDetail + code, 웹에서는 지금처럼 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ApiFallbackExceptionHandlerTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private MemberService memberService;

	private String accessToken;

	@BeforeEach
	void setUp() throws Exception {
		memberService.signup("fallback@example.com", "password123", "폴백");
		accessToken = login(mockMvc, "fallback@example.com", "password123").accessToken();
	}

	@Test
	@DisplayName("없는 API 경로 → 404 NOT_FOUND (ProblemDetail)")
	void 없는_경로() throws Exception {
		mockMvc.perform(bearer(get("/api/v1/nope"), accessToken))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("NOT_FOUND"))
			.andExpect(jsonPath("$.instance").value("/api/v1/nope"))
			.andExpect(jsonPath("$.trace").doesNotExist());
	}

	@Test
	@DisplayName("지원하지 않는 메서드 → 405 METHOD_NOT_ALLOWED + Allow 헤더")
	void 지원하지_않는_메서드() throws Exception {
		mockMvc.perform(bearer(delete("/api/v1/subscriptions"), accessToken))
			.andExpect(status().isMethodNotAllowed())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
			.andExpect(header().string("Allow", containsString("GET")))
			.andExpect(header().string("Allow", containsString("POST")));
	}

	@Test
	@DisplayName("토큰 없이 없는 API 경로 → 인증이 먼저라 401 (경로 존재 여부를 알려 주지 않음)")
	void 토큰_없이_없는_경로() throws Exception {
		mockMvc.perform(get("/api/v1/nope"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	@Test
	@WithMockUser
	@DisplayName("웹 화면의 없는 경로는 ProblemDetail이 아니라 기존 처리(404)")
	void 웹_없는_경로() throws Exception {
		mockMvc.perform(get("/no-such-page"))
			.andExpect(status().isNotFound())
			.andExpect(content().string(not(containsString("\"code\""))));
	}
}
