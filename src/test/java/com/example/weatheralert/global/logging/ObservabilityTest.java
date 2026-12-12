package com.example.weatheralert.global.logging;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** 요청 ID(X-Request-Id)와 Actuator 공개 범위 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ObservabilityTest {

	@Autowired
	MockMvc mockMvc;

	@Test
	@DisplayName("모든 응답에 새 요청 ID(8자리)가 붙는다. 오류 응답(/api 401)도 마찬가지")
	void 요청ID_생성() throws Exception {
		mockMvc.perform(get("/"))
			.andExpect(header().string(RequestIds.HEADER, matchesPattern("[0-9a-f]{8}")));
		mockMvc.perform(get("/api/v1/subscriptions"))
			.andExpect(status().isUnauthorized())
			.andExpect(header().string(RequestIds.HEADER, matchesPattern("[0-9a-f]{8}")));
	}

	@Test
	@DisplayName("요청에 올바른 X-Request-Id가 있으면 그대로 쓰고, 이상한 값이면 새로 만든다")
	void 요청ID_전달() throws Exception {
		mockMvc.perform(get("/").header(RequestIds.HEADER, "app-123"))
			.andExpect(header().string(RequestIds.HEADER, "app-123"));
		mockMvc.perform(get("/").header(RequestIds.HEADER, "bad id\n[FAKE LOG]"))
			.andExpect(header().string(RequestIds.HEADER, matchesPattern("[0-9a-f]{8}")));
	}

	@Test
	@DisplayName("health는 로그인 없이 status만 보인다 (세부 항목은 숨김)")
	void health_익명() throws Exception {
		mockMvc.perform(get("/actuator/health"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("UP"))
			.andExpect(jsonPath("$.components").doesNotExist());
	}

	@Test
	@DisplayName("ADMIN으로 로그인하면 health 세부 항목(db, kma)이 보인다")
	void health_관리자() throws Exception {
		mockMvc.perform(get("/actuator/health").with(user("admin").roles("ADMIN")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.components.db.status").value("UP"))
			.andExpect(jsonPath("$.components.kma.status").exists());
	}

	@Test
	@DisplayName("info는 공개, 그 밖의 Actuator 엔드포인트(env 등)는 노출하지 않는다")
	void actuator_노출_범위() throws Exception {
		mockMvc.perform(get("/actuator/info"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.java.version").exists());
		mockMvc.perform(get("/actuator/env").with(user("admin").roles("ADMIN")))
			.andExpect(status().isNotFound());
	}
}
