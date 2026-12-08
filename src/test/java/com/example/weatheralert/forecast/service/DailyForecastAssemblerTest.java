package com.example.weatheralert.forecast.service;

import static com.example.weatheralert.forecast.ForecastFixtures.DATE;
import static com.example.weatheralert.forecast.ForecastFixtures.item;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.weatheralert.forecast.ForecastFixtures;
import com.example.weatheralert.forecast.client.BaseDateTime;
import com.example.weatheralert.forecast.client.KmaForecastItem;
import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.dto.HourlyForecast;
import com.example.weatheralert.forecast.dto.PrecipitationType;
import com.example.weatheralert.forecast.dto.SkyCondition;
import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DailyForecastAssemblerTest {

	private static final BaseDateTime BASE = new BaseDateTime(DATE, LocalTime.of(5, 0));

	@Test
	@DisplayName("하루 요약: TMN/TMX 우선, 최대 강수확률, 가장 많이 나온 강수형태/하늘상태")
	void 하루_요약() {
		DailyForecast f = assemble(ForecastFixtures.sampleItems());

		assertThat(f.regionName()).isEqualTo("서울특별시 종로구");
		assertThat(f.baseDateTime()).isEqualTo(DATE.atTime(5, 0));
		assertThat(f.minTemperature()).isEqualTo(-3.0); // TMP 최저(-2)가 아니라 TMN
		assertThat(f.maxTemperature()).isEqualTo(6.0);  // TMP 최고(5)가 아니라 TMX
		assertThat(f.maxPrecipitationProbability()).isEqualTo(70);
		assertThat(f.precipitationType()).isEqualTo(PrecipitationType.RAIN); // 비 2회 > 눈 1회
		assertThat(f.sky()).isEqualTo(SkyCondition.CLOUDY);                 // 흐림 3회
	}

	@Test
	@DisplayName("시간대별: 해당 날짜만, 시각 순으로, PCP 문자열 파싱")
	void 시간대별() {
		List<HourlyForecast> hourly = assemble(ForecastFixtures.sampleItems()).hourly();

		assertThat(hourly).extracting(HourlyForecast::time)
			.containsExactly(LocalTime.of(6, 0), LocalTime.of(9, 0), LocalTime.of(12, 0),
				LocalTime.of(15, 0), LocalTime.of(18, 0)); // 다음 날 00시는 제외
		HourlyForecast noon = hourly.get(2);
		assertThat(noon.temperature()).isEqualTo(4.0);
		assertThat(noon.precipitation()).isEqualTo("1mm 미만");
		assertThat(noon.precipitationMm()).isEqualTo(0.0);
		assertThat(noon.humidity()).isEqualTo(75);
		assertThat(noon.windSpeed()).isEqualTo(3.0);
		assertThat(hourly.get(3).precipitationMm()).isEqualTo(1.0);
	}

	@Test
	@DisplayName("늦은 발표라 TMN/TMX가 없으면 시간별 기온의 최저/최고로 대체")
	void TMN_TMX_없음() {
		List<KmaForecastItem> withoutMinMax = ForecastFixtures.sampleItems().stream()
			.filter(i -> !i.category().equals("TMN") && !i.category().equals("TMX"))
			.toList();

		DailyForecast f = assemble(withoutMinMax);

		assertThat(f.minTemperature()).isEqualTo(-2.0);
		assertThat(f.maxTemperature()).isEqualTo(5.0);
	}

	@Test
	@DisplayName("강수가 전혀 없으면 강수형태 NONE, 하늘상태 횟수가 같으면 더 흐린 쪽")
	void 강수없음_동률() {
		List<KmaForecastItem> items = List.of(
			item("TMP", DATE, "0900", "1"), item("SKY", DATE, "0900", "1"), item("PTY", DATE, "0900", "0"),
			item("TMP", DATE, "1200", "3"), item("SKY", DATE, "1200", "3"), item("PTY", DATE, "1200", "0"));

		DailyForecast f = assemble(items);

		assertThat(f.precipitationType()).isEqualTo(PrecipitationType.NONE);
		assertThat(f.sky()).isEqualTo(SkyCondition.MOSTLY_CLOUDY);
		assertThat(f.maxPrecipitationProbability()).isNull(); // POP 항목이 없으면 null
	}

	@Test
	@DisplayName("해당 날짜 예보가 없으면 FORECAST_NOT_AVAILABLE")
	void 예보_없음() {
		assertThatThrownBy(() -> DailyForecastAssembler.assemble(1L, "서울", BASE, DATE.plusDays(5),
			ForecastFixtures.sampleItems()))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORECAST_NOT_AVAILABLE));
	}

	private static DailyForecast assemble(List<KmaForecastItem> items) {
		return DailyForecastAssembler.assemble(1L, "서울특별시 종로구", BASE, DATE, items);
	}
}
