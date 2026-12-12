package com.example.weatheralert.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.weatheralert.forecast.dto.DailyForecast;
import com.example.weatheralert.forecast.dto.HourlyForecast;
import com.example.weatheralert.forecast.service.PrecipitationAmounts;
import com.example.weatheralert.forecast.dto.PrecipitationType;
import com.example.weatheralert.forecast.dto.SkyCondition;
import com.example.weatheralert.notification.dto.AlertCondition;
import com.example.weatheralert.notification.dto.AlertDecision;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 조건 판정 단위 테스트 (스프링 없이 순수 자바) */
class AlertRuleEvaluatorTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 10); // 목요일
	private static final String REGION = "서울특별시 종로구";

	private final AlertRuleEvaluator evaluator = new AlertRuleEvaluator();

	private static DailyForecast forecast(LocalDate date, Double min, Double max, Integer pop, PrecipitationType pty) {
		return new DailyForecast(1L, REGION, date, LocalDateTime.of(2026, 12, 10, 5, 0), min, max, pop, pty,
			SkyCondition.CLOUDY, List.of());
	}

	private static DailyForecast today(Double min, Double max, Integer pop) {
		return forecast(TODAY, min, max, pop, PrecipitationType.NONE);
	}

	private AlertDecision evaluate(Integer rain, Integer minBelow, Integer maxAbove, DailyForecast forecast) {
		return evaluator.evaluate(new AlertCondition(rain, minBelow, maxAbove), REGION, forecast, TODAY);
	}

	@Nested
	@DisplayName("강수확률: 최대 강수확률 ≥ 기준")
	class Rain {

		@ParameterizedTest(name = "기준 {0}%, 예보 {1}% → {2}")
		@CsvSource({"60, 70, true", "60, 60, true", "60, 59, false", "0, 0, true"})
		void 경계값(int threshold, int pop, boolean expected) {
			assertThat(evaluate(threshold, null, null, today(0.0, 5.0, pop)).matched()).isEqualTo(expected);
		}

		@Test
		@DisplayName("강수형태가 있으면 메시지에 함께 안내")
		void 강수형태_안내() {
			AlertDecision decision = evaluate(60, null, null,
				forecast(TODAY, 0.0, 5.0, 80, PrecipitationType.SNOW));

			assertThat(decision.body()).contains("강수확률 최대 80% (기준 60% 이상)", "눈 예보가 있어요.", "우산을 챙기세요.");
		}
	}

	@Nested
	@DisplayName("기온")
	class Temperature {

		@ParameterizedTest(name = "최저기온 기준 {0}℃ 이하, 예보 {1}℃ → {2}")
		@CsvSource({"0, -3.0, true", "0, 0.0, true", "0, 0.5, false", "-5, -5.0, true"})
		void 최저기온(int minBelow, double min, boolean expected) {
			assertThat(evaluate(null, minBelow, null, today(min, 10.0, 0)).matched()).isEqualTo(expected);
		}

		@ParameterizedTest(name = "최고기온 기준 {0}℃ 이상, 예보 {1}℃ → {2}")
		@CsvSource({"30, 31.0, true", "30, 30.0, true", "30, 29.9, false"})
		void 최고기온(int maxAbove, double max, boolean expected) {
			assertThat(evaluate(null, null, maxAbove, today(20.0, max, 0)).matched()).isEqualTo(expected);
		}
	}

	@Test
	@DisplayName("조건은 OR: 하나만 맞아도 발송, 맞은 조건만 이유에 들어간다")
	void 여러_조건() {
		AlertDecision decision = evaluate(60, 0, 30, today(-3.0, 6.0, 20));

		assertThat(decision.matched()).isTrue();
		assertThat(decision.reasons()).containsExactly("최저기온 -3℃ (기준 0℃ 이하)");
		assertThat(decision.body()).contains("따뜻하게 입으세요.").doesNotContain("우산");
	}

	@Test
	@DisplayName("모두 맞으면 이유 3개")
	void 모두_일치() {
		assertThat(evaluate(60, 0, 5, today(-3.0, 6.0, 70)).reasons()).hasSize(3);
	}

	@Test
	@DisplayName("예보 값이 없으면(null) 그 조건은 맞지 않은 것으로 본다")
	void 예보값_없음() {
		AlertDecision decision = evaluate(60, 0, 30, today(null, null, null));

		assertThat(decision.matched()).isFalse();
		assertThat(decision.reasons()).isEmpty();
	}

	@Test
	@DisplayName("제목/본문: 오늘·내일 표시, 지역, 예보 요약")
	void 메시지_형식() {
		AlertDecision todayDecision = evaluate(60, null, null, today(-3.0, 6.5, 70));
		assertThat(todayDecision.title()).isEqualTo("[날씨 알림] 오늘(12/10 목) 서울특별시 종로구");
		assertThat(todayDecision.body())
			.startsWith("오늘(12/10 목) 서울특별시 종로구 날씨 알림입니다.")
			.contains("예보 요약: 흐림 · 최저 -3℃ / 최고 6.5℃ · 강수확률 최대 70%");

		AlertDecision tomorrow = evaluator.evaluate(new AlertCondition(60, null, null), REGION,
			forecast(TODAY.plusDays(1), 1.0, 8.0, 70, PrecipitationType.RAIN), TODAY);
		assertThat(tomorrow.title()).isEqualTo("[날씨 알림] 내일(12/11 금) 서울특별시 종로구");
		assertThat(tomorrow.body()).contains("비 예보가 있어요.", "흐림 · 비 · 최저 1℃");
	}

	@Test
	@DisplayName("기온 표시: 정수는 소수점 없이, 없으면 '-'")
	void 기온_표시() {
		assertThat(AlertRuleEvaluator.temp(-3.0)).isEqualTo("-3℃");
		assertThat(AlertRuleEvaluator.temp(6.5)).isEqualTo("6.5℃");
		assertThat(AlertRuleEvaluator.temp(null)).isEqualTo("-");
	}

	/** 시간별 강수량만 다른 예보 (원문, 하한 mm) */
	private static HourlyForecast hour(int h, String pcp, Double mm) {
		return new HourlyForecast(LocalDate.of(2026, 12, 8), LocalTime.of(h, 0), 5.0, 60, PrecipitationType.RAIN, SkyCondition.CLOUDY, pcp, mm, 80,
			2.0);
	}

	@Test
	@DisplayName("하루 강수량: 시간별 합계, 범위·이상 값이 있으면 '이상', 정보가 없으면 표시 안 함")
	void 강수량_표시() {
		assertThat(PrecipitationAmounts.dailyTotal(List.of())).isNull();
		assertThat(PrecipitationAmounts.dailyTotal(List.of(hour(6, "강수없음", 0.0), hour(7, "강수없음", 0.0))))
			.isEqualTo("없음");
		assertThat(PrecipitationAmounts.dailyTotal(List.of(hour(6, "강수없음", 0.0), hour(7, "1mm 미만", 0.0))))
			.isEqualTo("1mm 미만");
		assertThat(PrecipitationAmounts.dailyTotal(
			List.of(hour(6, "1mm 미만", 0.0), hour(7, "1.0mm", 1.0), hour(8, "2.5mm", 2.5))))
			.isEqualTo("약 3.5mm");
		assertThat(PrecipitationAmounts.dailyTotal(List.of(hour(6, "3.0mm", 3.0), hour(7, "1.0mm", 1.0))))
			.isEqualTo("약 4mm");
		assertThat(PrecipitationAmounts.dailyTotal(
			List.of(hour(6, "30.0~50.0mm", 30.0), hour(7, "50.0mm 이상", 50.0))))
			.isEqualTo("80mm 이상");
	}

	@Test
	@DisplayName("예보 요약 끝에 강수량이 붙는다 (강수량은 조건이 아니라 요약 정보)")
	void 요약에_강수량() {
		DailyForecast f = new DailyForecast(1L, REGION, TODAY, LocalDateTime.of(2026, 12, 10, 5, 0), -1.0, 6.0, 70,
			PrecipitationType.RAIN, SkyCondition.CLOUDY, List.of(hour(6, "2.0mm", 2.0), hour(7, "1mm 미만", 0.0)));
		assertThat(AlertRuleEvaluator.summary(f))
			.isEqualTo("흐림 · 비 · 최저 -1℃ / 최고 6℃ · 강수확률 최대 70% · 강수량 약 2mm");
	}
}
