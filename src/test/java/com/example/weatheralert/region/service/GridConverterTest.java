package com.example.weatheralert.region.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GridConverterTest {

	private final GridConverter converter = new GridConverter();

	@Test
	@DisplayName("검증 기준: 서울시청(37.5665, 126.9780) → (60, 127)")
	void 서울시청() {
		assertThat(converter.toGrid(37.5665, 126.9780)).isEqualTo(new GridPoint(60, 127));
	}

	@Test
	@DisplayName("기준점(38N, 126E)은 정확히 (XO, YO) = (43, 136)")
	void 기준점은_원점_격자() {
		assertThat(converter.toGrid(38.0, 126.0)).isEqualTo(new GridPoint(43, 136));
	}

	@ParameterizedTest(name = "{0} → ({3}, {4})")
	@DisplayName("기상청 공개 격자 좌표표와 일치")
	@CsvSource({
		"서울 강남구,   37.5172, 127.0473, 61, 126",
		"부산 중구,     35.1063, 129.0323, 97, 74",
		"제주 제주시,   33.4996, 126.5312, 53, 38",
		"독도,          37.2426, 131.8669, 144, 123",
	})
	void 공개_좌표표와_일치(String name, double lat, double lon, int nx, int ny) {
		assertThat(converter.toGrid(lat, lon)).isEqualTo(new GridPoint(nx, ny));
	}

	@Test
	@DisplayName("같은 5km 격자 안의 가까운 두 지점은 같은 격자로 변환된다")
	void 가까운_지점은_같은_격자() {
		GridPoint cityHall = converter.toGrid(37.5665, 126.9780);
		GridPoint nearby = converter.toGrid(37.5670, 126.9785); // 약 70m 떨어진 지점

		assertThat(nearby).isEqualTo(cityHall);
	}

	@ParameterizedTest(name = "위도 {0}")
	@DisplayName("위도가 범위를 벗어나면 예외 (극점 ±90 포함)")
	@CsvSource({"90.0", "-90.0", "90.1", "-91.0", "NaN"})
	void 위도_범위_밖(double lat) {
		assertThatThrownBy(() -> converter.toGrid(lat, 127.0))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("위도");
	}

	@ParameterizedTest(name = "경도 {0}")
	@DisplayName("경도가 범위를 벗어나면 예외")
	@CsvSource({"180.1", "-180.1", "NaN"})
	void 경도_범위_밖(double lon) {
		assertThatThrownBy(() -> converter.toGrid(37.5, lon))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("경도");
	}

	@Test
	@DisplayName("한반도 밖(도쿄)은 기상청 격자 범위를 벗어나 예외")
	void 격자_범위_밖() {
		assertThatThrownBy(() -> converter.toGrid(35.6812, 139.7671))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("격자 범위");
	}
}
