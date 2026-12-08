package com.example.weatheralert.region.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.weatheralert.region.entity.Region;
import com.example.weatheralert.region.service.GridConverter;
import com.example.weatheralert.region.service.GridPoint;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/** data.sql 초기 데이터 검증: 테이블 생성 후 실행되는지, nx/ny가 GridConverter 계산값과 같은지 */
@SpringBootTest
@ActiveProfiles("test")
class RegionDataTest {

	@Autowired
	private RegionRepository regionRepository;

	private final GridConverter gridConverter = new GridConverter();

	@Test
	@DisplayName("data.sql로 지역 10곳이 들어간다")
	void 초기_지역_10곳() {
		assertThat(regionRepository.count()).isEqualTo(10);
	}

	@Test
	@DisplayName("모든 지역의 nx, ny는 위경도를 GridConverter로 변환한 값과 같다")
	void 격자_좌표_검증() {
		List<Region> regions = regionRepository.findAllByOrderByIdAsc();

		assertThat(regions).allSatisfy(region -> {
			GridPoint expected = gridConverter.toGrid(region.getLatitude(), region.getLongitude());
			assertThat(new GridPoint(region.getNx(), region.getNy()))
				.as(region.getFullName())
				.isEqualTo(expected);
		});
	}

	@Test
	@DisplayName("요구사항의 지역 구성: 서울 2곳 + 부산, 대구, 인천, 광주, 대전, 울산, 수원, 제주")
	void 지역_구성() {
		List<String> names = regionRepository.findAllByOrderByIdAsc().stream()
			.map(Region::getFullName)
			.toList();

		assertThat(names).filteredOn(n -> n.startsWith("서울특별시")).hasSize(2);
		assertThat(names).anyMatch(n -> n.startsWith("부산"))
			.anyMatch(n -> n.startsWith("대구"))
			.anyMatch(n -> n.startsWith("인천"))
			.anyMatch(n -> n.startsWith("광주"))
			.anyMatch(n -> n.startsWith("대전"))
			.anyMatch(n -> n.startsWith("울산"))
			.anyMatch(n -> n.contains("수원"))
			.anyMatch(n -> n.startsWith("제주"));
	}
}
