package com.example.weatheralert.forecast.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ForecastValueParserTest {

	@ParameterizedTest(name = "\"{0}\" → {1}mm")
	@DisplayName("PCP 강수량 문자열 → mm 하한값")
	@CsvSource({
		"강수없음, 0.0",
		"1mm 미만, 0.0",
		"1.0mm 미만, 0.0",
		"1.0mm, 1.0",
		"6.5mm, 6.5",
		"30.0~50.0mm, 30.0",
		"50.0mm 이상, 50.0",
	})
	void 강수량_파싱(String pcp, double expected) {
		assertThat(ForecastValueParser.parsePrecipitationMm(pcp)).isEqualTo(expected);
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = {"알수없음", "-"})
	@DisplayName("강수량을 해석할 수 없으면 null")
	void 강수량_해석불가(String pcp) {
		assertThat(ForecastValueParser.parsePrecipitationMm(pcp)).isNull();
	}

	@Test
	@DisplayName("숫자 값: 정상, 음수, 공백, 문자, 결측값(-999, 900 이상)")
	void 숫자_파싱() {
		assertThat(ForecastValueParser.parseNumber("5")).isEqualTo(5.0);
		assertThat(ForecastValueParser.parseNumber("-3.0")).isEqualTo(-3.0);
		assertThat(ForecastValueParser.parseNumber(" 2.5 ")).isEqualTo(2.5);
		assertThat(ForecastValueParser.parseNumber("강수없음")).isNull();
		assertThat(ForecastValueParser.parseNumber("")).isNull();
		assertThat(ForecastValueParser.parseNumber(null)).isNull();
		assertThat(ForecastValueParser.parseNumber("-999")).isNull();
		assertThat(ForecastValueParser.parseNumber("900")).isNull();
		assertThat(ForecastValueParser.parseInteger("70")).isEqualTo(70);
	}
}
