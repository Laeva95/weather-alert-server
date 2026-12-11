package com.example.weatheralert.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** API 테스트 공통: 로그인해서 토큰 받기, Bearer 헤더 붙이기 */
public final class ApiTestSupport {

	private ApiTestSupport() {
	}

	public record Tokens(String accessToken, String refreshToken) {
	}

	public static Tokens login(MockMvc mockMvc, String email, String password) throws Exception {
		String body = mockMvc.perform(post("/api/v1/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"email": "%s", "password": "%s"}""".formatted(email, password)))
			.andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();
		return new Tokens(JsonPath.read(body, "$.accessToken"), JsonPath.read(body, "$.refreshToken"));
	}

	public static MockHttpServletRequestBuilder bearer(MockHttpServletRequestBuilder request, String accessToken) {
		return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
	}

	public static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
		return request.contentType(MediaType.APPLICATION_JSON).content(body);
	}
}
