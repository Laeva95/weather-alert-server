package com.example.weatheralert.global.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** 화면의 CSS/JS를 외부 CDN이 아니라 우리 서버가 제공하는지 (CDN 장애로 화면이 깨진 적이 있음) */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StaticAssetsTest {

	private static final Pattern ASSET =
		Pattern.compile("<(?:link rel=\"stylesheet\" href|script src)=\"([^\"]+)\"");

	@Autowired
	private MockMvc mockMvc;

	@ParameterizedTest
	@ValueSource(strings = {"/", "/login", "/signup", "/forecast"})
	@DisplayName("화면이 쓰는 CSS/JS는 모두 우리 서버 주소이고, 로그인 없이 받을 수 있고, 브라우저에 보관된다")
	void 정적_파일(String page) throws Exception {
		String html = mockMvc.perform(get(page)).andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();
		List<String> assets = ASSET.matcher(html).results().map((MatchResult m) -> m.group(1)).toList();

		assertThat(assets).hasSize(2).allMatch(url -> url.startsWith("/webjars/"));
		for (String url : assets) {
			mockMvc.perform(get(url))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "max-age=604800"));
		}
	}
}
