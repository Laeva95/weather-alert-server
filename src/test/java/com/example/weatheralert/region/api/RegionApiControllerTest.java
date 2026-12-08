package com.example.weatheralert.region.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RegionApiControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	@DisplayName("GET /api/v1/regions: 인증 없이 지역 목록을 camelCase JSON으로 반환")
	void 지역_목록() throws Exception {
		mockMvc.perform(get("/api/v1/regions"))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.length()").value(10))
			.andExpect(jsonPath("$[0].id").value(1))
			.andExpect(jsonPath("$[0].sido").value("서울특별시"))
			.andExpect(jsonPath("$[0].sigungu").value("종로구"))
			.andExpect(jsonPath("$[0].fullName").value("서울특별시 종로구"))
			.andExpect(jsonPath("$[0].nx").value(60))
			.andExpect(jsonPath("$[0].ny").value(127));
	}
}
