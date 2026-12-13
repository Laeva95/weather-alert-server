package com.example.weatheralert.region.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.example.weatheralert.region.entity.Region;
import com.example.weatheralert.region.service.GridConverter;
import com.example.weatheralert.region.service.GridPoint;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

/** 전국 지역 데이터 검증 (data.sql). 운영 DB의 Flyway 데이터와 같은지는 FlywayMigrationTest가 비교한다. */
@SpringBootTest
@ActiveProfiles("test")
class RegionDataTest {

	/** 격자 경계에 있어서 기상청 엑셀 값이 변환 공식과 한 칸 다른 곳. 엑셀 값을 그대로 쓴다. */
	private static final Set<String> GRID_BOUNDARY = Set.of("경상북도 청송군", "경상남도 창원시 진해구");

	@Autowired
	private RegionRepository regionRepository;

	private final GridConverter gridConverter = new GridConverter();

	@Test
	@DisplayName("전국 시·군·구 256곳, 시도는 16곳")
	void 지역_수() {
		List<Region> regions = regionRepository.findAll();
		assertThat(regions).hasSize(256);
		assertThat(regions).extracting(Region::getSido).containsOnly(
			"서울특별시", "부산광역시", "대구광역시", "인천광역시", "대전광역시", "울산광역시", "세종특별자치시",
			"전남광주통합특별시", "경기도", "강원특별자치도", "충청북도", "충청남도", "전북특별자치도", "경상북도",
			"경상남도", "제주특별자치도");
	}

	@Test
	@DisplayName("처음부터 있던 10곳은 id, 위경도, 격자가 바뀌지 않았다 (등록된 알림과 앱이 쓰고 있음)")
	void 기존_지역_유지() {
		assertThat(regionRepository.findAll(Sort.by("id")).subList(0, 10))
			.extracting(Region::getId, Region::getFullName, Region::getLatitude, Region::getLongitude, Region::getNx,
				Region::getNy)
			.containsExactly(
				tuple(1L, "서울특별시 종로구", 37.5735, 126.9790, 60, 127),
				tuple(2L, "서울특별시 강남구", 37.5172, 127.0473, 61, 126),
				tuple(3L, "부산광역시 중구", 35.1063, 129.0323, 97, 74),
				tuple(4L, "대구광역시 중구", 35.8693, 128.6062, 89, 90),
				tuple(5L, "인천광역시 남동구", 37.4473, 126.7314, 56, 124),
				tuple(6L, "전남광주통합특별시 서구", 35.1520, 126.8895, 59, 74), // 2026년 7월 이름만 변경 (옛 광주광역시 서구)
				tuple(7L, "대전광역시 서구", 36.3504, 127.3845, 67, 100),
				tuple(8L, "울산광역시 남구", 35.5439, 129.3300, 102, 84),
				tuple(9L, "경기도 수원시 팔달구", 37.2636, 127.0286, 61, 120),
				tuple(10L, "제주특별자치도 제주시", 33.4996, 126.5312, 53, 38));
	}

	@Test
	@DisplayName("중복 지역이 없다 (띄어쓰기만 다른 이름도 중복으로 본다)")
	void 중복_없음() {
		assertThat(regionRepository.findAll())
			.extracting(region -> (region.getSido() + region.getSigungu()).replace(" ", ""))
			.doesNotHaveDuplicates();
	}

	@Test
	@DisplayName("위경도는 대한민국 범위, 격자는 기상청 격자 범위 안이다")
	void 값_범위() {
		assertThat(regionRepository.findAll()).allSatisfy(region -> {
			assertThat(region.getLatitude()).as(region.getFullName()).isBetween(33.0, 38.7);
			assertThat(region.getLongitude()).as(region.getFullName()).isBetween(124.5, 132.0);
			assertThat(region.getNx()).as(region.getFullName()).isBetween(GridConverter.MIN_NX, GridConverter.MAX_NX);
			assertThat(region.getNy()).as(region.getFullName()).isBetween(GridConverter.MIN_NY, GridConverter.MAX_NY);
		});
	}

	@Test
	@DisplayName("격자는 위경도를 변환한 값과 같다 (격자 경계의 2곳만 한 칸 차이)")
	void 격자_좌표_검증() {
		assertThat(regionRepository.findAll()).allSatisfy(region -> {
			GridPoint expected = gridConverter.toGrid(region.getLatitude(), region.getLongitude());
			int tolerance = GRID_BOUNDARY.contains(region.getFullName()) ? 1 : 0;
			assertThat(Math.abs(region.getNx() - expected.nx())).as(region.getFullName()).isLessThanOrEqualTo(tolerance);
			assertThat(Math.abs(region.getNy() - expected.ny())).as(region.getFullName()).isLessThanOrEqualTo(tolerance);
		});
	}
}
