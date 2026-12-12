package com.example.weatheralert.forecast.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.example.weatheralert.forecast.ForecastFixtures;
import com.example.weatheralert.forecast.client.BaseDateTime;
import com.example.weatheralert.forecast.client.KmaForecastClient;
import com.example.weatheralert.forecast.client.KmaServerException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** 예보 API와 미리보기 화면. 기상청 클라이언트는 Mock, 현재 시각은 2026-12-08 07:00으로 고정. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ForecastApiControllerTest {

	@TestConfiguration
	static class FixedClockConfig {
		@Bean
		@Primary
		Clock fixedClock() {
			ZoneId seoul = ZoneId.of("Asia/Seoul");
			return Clock.fixed(LocalDateTime.of(2026, 12, 8, 7, 0).atZone(seoul).toInstant(), seoul);
		}
	}

	private static final BaseDateTime EXPECTED_BASE =
		new BaseDateTime(ForecastFixtures.DATE, LocalTime.of(5, 0)); // 07:00 기준 최근 발표

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private KmaForecastClient kmaForecastClient;

	@Test
	@DisplayName("GET /api/v1/forecasts?regionId=1 → 서울 종로구 격자(60,127)로 조회한 오늘 요약")
	void 오늘_예보() throws Exception {
		given(kmaForecastClient.getVillageForecast(60, 127, EXPECTED_BASE)).willReturn(ForecastFixtures.sampleItems());

		mockMvc.perform(get("/api/v1/forecasts").param("regionId", "1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.regionId").value(1))
			.andExpect(jsonPath("$.regionName").value("서울특별시 종로구"))
			.andExpect(jsonPath("$.date").value("2026-12-08"))               // ISO-8601 문자열
			.andExpect(jsonPath("$.baseDateTime").value("2026-12-08T05:00:00"))
			.andExpect(jsonPath("$.minTemperature").value(-3.0))
			.andExpect(jsonPath("$.maxTemperature").value(6.0))
			.andExpect(jsonPath("$.maxPrecipitationProbability").value(70))
			.andExpect(jsonPath("$.precipitationType").value("RAIN"))
			.andExpect(jsonPath("$.sky").value("CLOUDY"))
			.andExpect(jsonPath("$.hourly.length()").value(5))
			.andExpect(jsonPath("$.hourly[2].time").value("12:00:00"))
			.andExpect(jsonPath("$.hourly[2].precipitation").value("1mm 미만"));
	}

	@Test
	@DisplayName("기상청 장애 → 503 ProblemDetail, code=WEATHER_API_UNAVAILABLE, 사용자용 메시지")
	void 외부API_장애() throws Exception {
		given(kmaForecastClient.getVillageForecast(eq(60), eq(127), any())).willThrow(new KmaServerException(502));

		mockMvc.perform(get("/api/v1/forecasts").param("regionId", "1"))
			.andExpect(status().isServiceUnavailable())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
			.andExpect(jsonPath("$.status").value(503))
			.andExpect(jsonPath("$.code").value("WEATHER_API_UNAVAILABLE"))
			.andExpect(jsonPath("$.detail").value(containsString("잠시 후 다시 시도")))
			.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(containsString("502")))) // 내부 정보 숨김
			.andExpect(jsonPath("$.instance").value("/api/v1/forecasts"));
	}

	@Test
	@DisplayName("없는 지역 → 404 REGION_NOT_FOUND")
	void 없는_지역() throws Exception {
		mockMvc.perform(get("/api/v1/forecasts").param("regionId", "999"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("REGION_NOT_FOUND"));
	}

	@Test
	@DisplayName("regionId 누락 / 숫자가 아님 → 400 INVALID_INPUT")
	void 잘못된_파라미터() throws Exception {
		mockMvc.perform(get("/api/v1/forecasts"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		mockMvc.perform(get("/api/v1/forecasts").param("regionId", "abc"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	@DisplayName("예보 범위 밖 날짜 → 404 FORECAST_NOT_AVAILABLE")
	void 예보_범위_밖() throws Exception {
		given(kmaForecastClient.getVillageForecast(eq(60), eq(127), any())).willReturn(ForecastFixtures.sampleItems());

		mockMvc.perform(get("/api/v1/forecasts").param("regionId", "1").param("date", "2026-12-20"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("FORECAST_NOT_AVAILABLE"));
	}

	@Test
	@DisplayName("웹 미리보기: 지역을 고르면 오늘 요약과 시간대별 표를 보여준다")
	void 미리보기_화면() throws Exception {
		given(kmaForecastClient.getVillageForecast(eq(60), eq(127), any())).willReturn(ForecastFixtures.sampleItems());

		mockMvc.perform(get("/forecast").param("regionId", "1"))
			.andExpect(status().isOk())
			.andExpect(view().name("forecast/preview"))
			.andExpect(model().attributeExists("forecast", "regions"))
			.andExpect(content().string(containsString("서울특별시 종로구")))
			.andExpect(content().string(containsString("-3.0℃")))
			.andExpect(content().string(containsString("1mm 미만")));
	}

	@Test
	@DisplayName("웹 미리보기: 기상청 장애 시 에러 페이지 대신 안내 문구")
	void 미리보기_장애() throws Exception {
		given(kmaForecastClient.getVillageForecast(eq(60), eq(127), any())).willThrow(new KmaServerException(500));

		mockMvc.perform(get("/forecast").param("regionId", "1"))
			.andExpect(status().isOk())
			.andExpect(model().attributeExists("errorMessage"))
			.andExpect(content().string(containsString("잠시 후 다시 시도")));
	}

	@Test
	@DisplayName("웹 미리보기: 지역을 고르기 전에는 선택 화면만")
	void 미리보기_첫화면() throws Exception {
		mockMvc.perform(get("/forecast"))
			.andExpect(status().isOk())
			.andExpect(model().attributeDoesNotExist("forecast"))
			.andExpect(content().string(containsString("지역을 선택하세요")));
	}

	@Test
	@DisplayName("GET /api/v1/forecasts/hourly → 지금(07시)부터 24시간, 항목마다 날짜 포함. 로그인 불필요")
	void 시간별_24시간() throws Exception {
		given(kmaForecastClient.getVillageForecast(60, 127, EXPECTED_BASE))
			.willReturn(ForecastFixtures.hourlyItems(ForecastFixtures.DATE.atTime(6, 0), 72));

		mockMvc.perform(get("/api/v1/forecasts/hourly").param("regionId", "1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.regionName").value("서울특별시 종로구"))
			.andExpect(jsonPath("$.baseDateTime").value("2026-12-08T05:00:00"))
			.andExpect(jsonPath("$.hourly.length()").value(24))
			.andExpect(jsonPath("$.hourly[0].date").value("2026-12-08"))
			.andExpect(jsonPath("$.hourly[0].time").value("07:00:00"))
			.andExpect(jsonPath("$.hourly[23].date").value("2026-12-09"))
			.andExpect(jsonPath("$.hourly[23].time").value("06:00:00"));
	}

	@Test
	@DisplayName("웹 미리보기: 날짜가 바뀌는 곳에 오늘/내일 구분 줄이 한 번씩")
	void 미리보기_날짜_구분() throws Exception {
		given(kmaForecastClient.getVillageForecast(eq(60), eq(127), any()))
			.willReturn(ForecastFixtures.hourlyItems(ForecastFixtures.DATE.atTime(6, 0), 72));

		String html = mockMvc.perform(get("/forecast").param("regionId", "1"))
			.andExpect(status().isOk())
			.andReturn().getResponse().getContentAsString();

		String table = html.substring(html.indexOf("<tbody>"), html.indexOf("</tbody>")); // 카드의 날짜는 빼고 표만
		assertThat(table).containsOnlyOnce("오늘 12월 8일").containsOnlyOnce("내일 12월 9일");
	}

	/** 07시 기준: 오늘(12/8 06시~)부터 12/11 05시까지 → 온전한 날은 12/9, 12/10 */
	private void givenThreeDays() {
		given(kmaForecastClient.getVillageForecast(eq(60), eq(127), any()))
			.willReturn(ForecastFixtures.hourlyItems(ForecastFixtures.DATE.atTime(6, 0), 72));
	}

	@Test
	@DisplayName("GET /api/v1/forecasts/dates → 하루 예보를 볼 수 있는 날짜")
	void 날짜_목록() throws Exception {
		givenThreeDays();

		mockMvc.perform(get("/api/v1/forecasts/dates").param("regionId", "1"))
			.andExpect(status().isOk())
			.andExpect(content().json("[\"2026-12-08\",\"2026-12-09\",\"2026-12-10\"]"));
	}

	@Test
	@DisplayName("웹 미리보기 날짜 이동: 오늘은 이전 없음, 가운데는 양쪽, 마지막 날은 다음 없음")
	void 날짜_이동() throws Exception {
		givenThreeDays();

		mockMvc.perform(get("/forecast").param("regionId", "1"))
			.andExpect(model().attributeDoesNotExist("prevDate"))
			.andExpect(model().attribute("nextDate", ForecastFixtures.DATE.plusDays(1)))
			.andExpect(content().string(containsString("오늘 12월 8일 (화)")))
			.andExpect(content().string(containsString("앞으로 24시간 예보")));

		mockMvc.perform(get("/forecast").param("regionId", "1").param("date", "2026-12-09"))
			.andExpect(model().attribute("prevDate", ForecastFixtures.DATE))
			.andExpect(model().attribute("nextDate", ForecastFixtures.DATE.plusDays(2)))
			.andExpect(content().string(containsString("내일 12월 9일 (수)")))
			.andExpect(content().string(containsString("/forecast?regionId=1&amp;date=2026-12-10")))
			.andExpect(content().string(containsString("시간별 예보")));

		mockMvc.perform(get("/forecast").param("regionId", "1").param("date", "2026-12-10"))
			.andExpect(model().attributeDoesNotExist("nextDate"))
			.andExpect(content().string(containsString("모레 12월 10일 (목)")));
	}

	@Test
	@DisplayName("웹 미리보기: 하루가 온전히 없는 날짜를 주소로 직접 열면 안내 문구")
	void 날짜_범위_밖() throws Exception {
		givenThreeDays();

		for (String date : new String[] {"2026-12-07", "2026-12-11", "2027-01-01"}) {
			mockMvc.perform(get("/forecast").param("regionId", "1").param("date", date))
				.andExpect(status().isOk())
				.andExpect(model().attributeDoesNotExist("forecast"))
				.andExpect(content().string(containsString("해당 날짜의 예보가 아직 없습니다.")));
		}
	}
}
