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
			.andExpect(jsonPath("$.length()").value(256))
			.andExpect(jsonPath("$[?(@.id == 1)].id").value(1))
			.andExpect(jsonPath("$[?(@.id == 1)].sido").value("서울특별시"))
			.andExpect(jsonPath("$[?(@.id == 1)].sigungu").value("종로구"))
			.andExpect(jsonPath("$[?(@.id == 1)].fullName").value("서울특별시 종로구"))
			.andExpect(jsonPath("$[?(@.id == 1)].nx").value(60))
			.andExpect(jsonPath("$[?(@.id == 1)].ny").value(127))
			.andExpect(jsonPath("$[?(@.id == 1)].latitude").value(37.5735))
			.andExpect(jsonPath("$[?(@.id == 1)].longitude").value(126.9790));
	}

	@Test
	@DisplayName("순서: 서울이 맨 앞, 나머지 시도와 시군구는 가나다순. 세종은 이름을 한 번만 쓴다")
	void 순서() throws Exception {
		mockMvc.perform(get("/api/v1/regions"))
			.andExpect(jsonPath("$[0].fullName").value("서울특별시 강남구"))
			.andExpect(jsonPath("$[24].sido").value("서울특별시"))
			.andExpect(jsonPath("$[25].fullName").value("강원특별자치도 강릉시"))
			.andExpect(jsonPath("$[255].fullName").value("충청북도 충주시"))
			.andExpect(jsonPath("$[?(@.sido == '세종특별자치시')].fullName").value("세종특별자치시"));
	}
}
