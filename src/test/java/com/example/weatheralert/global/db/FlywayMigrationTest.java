package com.example.weatheralert.global.db;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.weatheralert.region.repository.RegionRepository;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * prod처럼 Flyway 마이그레이션으로 스키마를 만들고, Hibernate validate로 엔티티와 맞는지 검사한다.
 * 엔티티에 필드를 추가했는데 마이그레이션(V4__...)을 안 만들면 이 테스트가 실패한다 → prod 시작 실패를 미리 잡는다.
 *
 * <p>실제 MySQL이 아니라 H2(MySQL 모드)에서 실행한다. 실제 MySQL 확인은 docker-compose로 한다 (README).
 */
@SpringBootTest(properties = {
	"spring.datasource.url=jdbc:h2:mem:flyway-test;MODE=MySQL;DB_CLOSE_DELAY=-1",
	"spring.flyway.enabled=true",
	"spring.jpa.hibernate.ddl-auto=validate",
	"spring.jpa.defer-datasource-initialization=false",
	"spring.sql.init.mode=never"
})
@ActiveProfiles("test")
class FlywayMigrationTest {

	@Autowired
	JdbcTemplate jdbcTemplate;

	@Autowired
	RegionRepository regionRepository;

	@Test
	@DisplayName("마이그레이션이 모두 성공하고, 만든 스키마가 엔티티와 맞는다 (validate 통과 = 컨텍스트 시작 성공)")
	void 마이그레이션_적용() {
		// version이 null인 행은 Flyway가 스키마를 만들었다는 표시라서 뺀다
		List<String> versions = jdbcTemplate.queryForList(
			"select \"version\" from \"flyway_schema_history\" where \"success\" = true and \"version\" is not null"
				+ " order by \"installed_rank\"", String.class);
		assertThat(versions).containsExactly("1", "2", "3");
	}

	@Test
	@DisplayName("V2로 초기 지역 10곳이 들어간다")
	void 초기_지역_데이터() {
		assertThat(regionRepository.count()).isEqualTo(10);
	}
}
