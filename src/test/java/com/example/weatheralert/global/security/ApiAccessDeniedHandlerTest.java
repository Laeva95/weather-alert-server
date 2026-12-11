package com.example.weatheralert.global.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import tools.jackson.databind.json.JsonMapper;

/** 권한 부족(403) 응답 모양. 아직 관리자 전용 API가 없어서 핸들러를 직접 호출해 확인한다. */
class ApiAccessDeniedHandlerTest {

	@Test
	@DisplayName("403 ProblemDetail + code=ACCESS_DENIED")
	void 권한_없음() throws Exception {
		ApiAccessDeniedHandler handler = new ApiAccessDeniedHandler(new ApiProblemWriter(JsonMapper.builder().build()));
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/admin/members");
		MockHttpServletResponse response = new MockHttpServletResponse();

		handler.handle(request, response, new AccessDeniedException("denied"));

		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentType()).startsWith("application/problem+json");
		assertThat(response.getContentAsString())
			.contains("\"code\":\"ACCESS_DENIED\"", "\"status\":403", "\"instance\":\"/api/v1/admin/members\"");
	}
}
