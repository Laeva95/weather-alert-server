package com.example.weatheralert.forecast.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.example.weatheralert.forecast.ForecastFixtures;
import com.example.weatheralert.forecast.client.BaseDateTime;
import com.example.weatheralert.forecast.client.KmaForecastClient;
import com.example.weatheralert.forecast.client.KmaForecastItem;
import com.example.weatheralert.forecast.client.KmaServerException;
import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.dto.HourlyForecast;
import com.example.weatheralert.forecast.dto.HourlyForecasts;
import com.example.weatheralert.global.error.BusinessException;
import com.example.weatheralert.global.error.ErrorCode;
import com.example.weatheralert.region.entity.Region;
import com.example.weatheralert.region.service.RegionService;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 24시간 예보와 밤늦은 시각의 "오늘" 처리. 기상청 클라이언트는 Mock, 현재 시각은 테스트마다 고정. */
class ForecastServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 12);
	private static final LocalDate TOMORROW = TODAY.plusDays(1);
	private static final BaseDateTime LAST_NIGHT = new BaseDateTime(TODAY.minusDays(1), LocalTime.of(23, 0));
	private static final BaseDateTime EVENING = new BaseDateTime(TODAY, LocalTime.of(20, 0));

	private final KmaForecastClient client = mock(KmaForecastClient.class);
	private final RegionService regionService = mock(RegionService.class);

	@BeforeEach
	void setUp() {
		Region region = mock(Region.class);
		given(region.getId()).willReturn(1L);
		given(region.getFullName()).willReturn("서울특별시 종로구");
		given(regionService.getRegion(1L)).willReturn(region);
	}

	private ForecastService serviceAt(LocalDateTime now) {
		ZoneId seoul = ZoneId.of("Asia/Seoul");
		Clock clock = Clock.fixed(now.atZone(seoul).toInstant(), seoul);
		return new ForecastService(regionService, client, new BaseTimeCalculator(clock), clock);
	}

	private void givenItems(List<KmaForecastItem> items) {
		given(client.getVillageForecast(anyInt(), anyInt(), any())).willReturn(items);
	}

	@Test
	@DisplayName("21:30 → 오늘 21시부터 내일 20시까지 1시간 간격 24개 (지난 시간은 빼고, 자정을 넘어 이어진다)")
	void 자정을_넘는_24시간() {
		LocalDateTime firstHour = TODAY.atTime(18, 0); // 17시 발표라고 치고 18시부터 72시간
		givenItems(ForecastFixtures.hourlyItems(firstHour, 72));

		HourlyForecasts result = serviceAt(TODAY.atTime(21, 30)).getNext24Hours(1L);

		List<LocalDateTime> expected = new ArrayList<>();
		for (int i = 0; i < 24; i++) {
			expected.add(TODAY.atTime(21, 0).plusHours(i));
		}
		assertThat(result.hourly()).extracting(h -> h.date().atTime(h.time())).isEqualTo(expected);
		assertThat(result.hourly().getFirst().temperature()).isEqualTo(3.0); // 18시(0℃)부터 3시간 뒤
		assertThat(result.hourly().getLast().date()).isEqualTo(TOMORROW);
	}

	@Test
	@DisplayName("새 발표 직후(20:15)라 현재 시가 발표에 없으면 다음 시부터 24개")
	void 발표_직후() {
		givenItems(ForecastFixtures.hourlyItems(TODAY.atTime(21, 0), 72));

		List<HourlyForecast> hourly = serviceAt(TODAY.atTime(20, 15)).getNext24Hours(1L).hourly();

		assertThat(hourly).hasSize(24);
		assertThat(hourly.getFirst().time()).isEqualTo(LocalTime.of(21, 0));
	}

	@Test
	@DisplayName("TMN/TMX만 있는 시각은 시간별 예보로 치지 않는다")
	void TMN_TMX_제외() {
		List<KmaForecastItem> items = new ArrayList<>(ForecastFixtures.hourlyItems(TODAY.atTime(7, 0), 2));
		items.add(ForecastFixtures.item("TMX", TODAY, "1500", "6.0"));
		givenItems(items);

		assertThat(serviceAt(TODAY.atTime(7, 0)).getNext24Hours(1L).hourly()).hasSize(2);
	}

	@Test
	@DisplayName("앞으로의 예보가 하나도 없으면 FORECAST_NOT_AVAILABLE")
	void 예보_없음() {
		givenItems(List.of());

		assertThatThrownBy(() -> serviceAt(TODAY.atTime(7, 0)).getNext24Hours(1L))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORECAST_NOT_AVAILABLE));
	}

	@Test
	@DisplayName("23:10부터는 새 발표에 오늘 시간이 없으므로 오늘 요약 대신 내일 요약. 23:09까지는 오늘")
	void 밤늦은_오늘() {
		givenItems(ForecastFixtures.hourlyItems(TODAY.atTime(21, 0), 72));
		assertThat(serviceAt(TODAY.atTime(23, 9)).getTodayForecast(1L).date()).isEqualTo(TODAY);

		givenItems(ForecastFixtures.hourlyItems(TOMORROW.atTime(0, 0), 72));
		assertThat(serviceAt(TODAY.atTime(23, 10)).getTodayForecast(1L).date()).isEqualTo(TOMORROW);
		// 자정이 지나면 날짜가 바뀌어 그 날이 "오늘"
		assertThat(serviceAt(TOMORROW.atTime(0, 5)).getTodayForecast(1L).date()).isEqualTo(TOMORROW);
	}

	/** 오늘 저녁 상황: 어제 23시 발표(오늘 0~23시 전체 + TMN/TMX)와 20시 발표(21시부터, 모두 8℃) */
	private void givenEvening() {
		List<KmaForecastItem> lastNight = new ArrayList<>();
		for (int h = 0; h < 24; h++) {
			String hhmm = "%02d00".formatted(h);
			lastNight.add(ForecastFixtures.item("TMP", TODAY, hhmm, h >= 21 ? "5" : "10"));
			lastNight.add(ForecastFixtures.item("POP", TODAY, hhmm, h == 4 ? "80" : "10"));
			lastNight.add(ForecastFixtures.item("PCP", TODAY, hhmm, h == 4 || h == 22 ? "3.0mm" : "강수없음"));
		}
		lastNight.add(ForecastFixtures.item("TMN", TODAY, "0600", "6.0"));
		lastNight.add(ForecastFixtures.item("TMX", TODAY, "1500", "13.0"));

		List<KmaForecastItem> evening = new ArrayList<>();
		for (String hhmm : List.of("2100", "2200", "2300")) {
			evening.add(ForecastFixtures.item("TMP", TODAY, hhmm, "8"));
			evening.add(ForecastFixtures.item("POP", TODAY, hhmm, "20"));
			evening.add(ForecastFixtures.item("PCP", TODAY, hhmm, "강수없음"));
		}
		given(client.getVillageForecast(0, 0, LAST_NIGHT)).willReturn(lastNight);
		given(client.getVillageForecast(0, 0, EVENING)).willReturn(evening);
	}

	@Test
	@DisplayName("저녁에 봐도 카드는 0~23시 전체 기준: 최저/최고, 최대 강수확률, 누적 강수량. 남은 시간은 최신 발표 값")
	void 하루_전체_기준() {
		givenEvening();

		DailyForecast f = serviceAt(TODAY.atTime(20, 30)).getTodayForecast(1L);

		assertThat(f.hourly()).hasSize(24);
		assertThat(f.minTemperature()).isEqualTo(6.0);  // 남은 시간만 보면 8.0. 어젯밤 예보의 21시 5℃는 최신 값 8℃로 바뀜
		assertThat(f.maxTemperature()).isEqualTo(13.0); // 남은 시간만 보면 8.0
		assertThat(f.maxPrecipitationProbability()).isEqualTo(80); // 새벽 4시
		assertThat(PrecipitationAmounts.dailyTotal(f.hourly())).isEqualTo("약 3mm"); // 22시 비는 최신 발표에서 사라짐
		assertThat(f.hourly().get(21).temperature()).isEqualTo(8.0);
		assertThat(f.baseDateTime()).isEqualTo(TODAY.atTime(20, 0));
	}

	@Test
	@DisplayName("알림 판정용 예보는 남은 시간만: 이미 지난 새벽 비(80%)로 알림을 보내지 않는다")
	void 알림_판정은_남은_시간() {
		givenEvening();

		DailyForecast f = serviceAt(TODAY.atTime(20, 30)).getDailyForecast(1L, TODAY);

		assertThat(f.hourly()).hasSize(3);
		assertThat(f.maxPrecipitationProbability()).isEqualTo(20);
	}

	@Test
	@DisplayName("밤에 TMN보다 더 추워지면 시간별 최저를 쓴다")
	void 밤이_더_추운_날() {
		List<KmaForecastItem> items = new ArrayList<>(List.of(
			ForecastFixtures.item("TMP", TODAY, "0600", "3"), ForecastFixtures.item("TMN", TODAY, "0600", "2.0"),
			ForecastFixtures.item("TMP", TODAY, "2300", "-4")));
		givenItems(items);

		assertThat(serviceAt(TODAY.atTime(0, 30)).getTodayForecast(1L).minTemperature()).isEqualTo(-4.0);
	}

	@Test
	@DisplayName("어제 23시 발표만 실패하면 카드를 막지 않고 남은 시간만으로 요약한다")
	void 지난_시간_조회_실패() {
		givenEvening();
		given(client.getVillageForecast(0, 0, LAST_NIGHT)).willThrow(new KmaServerException(500));

		DailyForecast f = serviceAt(TODAY.atTime(20, 30)).getTodayForecast(1L);

		assertThat(f.hourly()).hasSize(3);
		assertThat(f.minTemperature()).isEqualTo(8.0);
	}

	@Test
	@DisplayName("내일 예보나 자정 직후에는 최신 발표에 하루가 다 있으므로 한 번만 조회한다")
	void 추가_조회_안함() {
		givenItems(ForecastFixtures.hourlyItems(TODAY.atTime(0, 0), 72));

		serviceAt(TODAY.atTime(0, 30)).getTodayForecast(1L);
		serviceAt(TODAY.atTime(20, 30)).getFullDayForecast(1L, TOMORROW);

		verify(client, times(2)).getVillageForecast(anyInt(), anyInt(), any());
	}

	@Test
	@DisplayName("볼 수 있는 날짜: 오늘(지난 시간이 빠져도 포함)부터 하루가 온전히 있는 날까지. 0시만 있는 마지막 날은 제외")
	void 볼_수_있는_날짜() {
		// 오늘 21시부터 사흘 뒤 0시까지 (76시간): 사흘 뒤 다음 날은 0시 하나뿐
		givenItems(ForecastFixtures.hourlyItems(TODAY.atTime(21, 0), 3 + 72 + 1));

		assertThat(serviceAt(TODAY.atTime(20, 30)).getAvailableDates(1L))
			.containsExactly(TODAY, TOMORROW, TODAY.plusDays(2), TODAY.plusDays(3));
	}

	@Test
	@DisplayName("볼 수 있는 날짜: 먼 날이 3시간 간격(0, 3, ... 21시)이어도 포함, 23:10 이후에는 내일부터")
	void 볼_수_있는_날짜_경계() {
		List<KmaForecastItem> items = new ArrayList<>(ForecastFixtures.hourlyItems(TOMORROW.atTime(0, 0), 24));
		for (int h = 0; h < 24; h += 3) {
			items.add(ForecastFixtures.item("TMP", TODAY.plusDays(2), "%02d00".formatted(h), "5"));
		}
		givenItems(items);

		assertThat(serviceAt(TODAY.atTime(23, 10)).getAvailableDates(1L))
			.containsExactly(TOMORROW, TODAY.plusDays(2));
	}
}
