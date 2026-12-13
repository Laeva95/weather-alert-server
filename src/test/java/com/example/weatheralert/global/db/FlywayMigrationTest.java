package com.example.weatheralert.global.db;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;

/**
 * prod처럼 Flyway 마이그레이션으로 스키마를 만들고, Hibernate validate로 엔티티와 맞는지 검사한다.
 * 엔티티에 필드를 추가했는데 마이그레이션(V5__...)을 안 만들면 이 테스트가 실패한다 → prod 시작 실패를 미리 잡는다.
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

	@Test
	@DisplayName("마이그레이션이 모두 성공하고, 만든 스키마가 엔티티와 맞는다 (validate 통과 = 컨텍스트 시작 성공)")
	void 마이그레이션_적용() {
		// version이 null인 행은 Flyway가 스키마를 만들었다는 표시라서 뺀다
		List<String> versions = jdbcTemplate.queryForList(
			"select \"version\" from \"flyway_schema_history\" where \"success\" = true and \"version\" is not null"
				+ " order by \"installed_rank\"", String.class);
		assertThat(versions).containsExactly("1", "2", "3", "4");
	}

	@Test
	@DisplayName("운영 DB(V2 + V4)와 local(data.sql)의 지역 데이터가 똑같다")
	void 지역_데이터_일치() {
		EmbeddedDatabase local = new EmbeddedDatabaseBuilder()
			.setType(EmbeddedDatabaseType.H2).setName("region-compare;MODE=MySQL").build();
		try {
			JdbcTemplate localJdbc = new JdbcTemplate(local);
			localJdbc.execute("create table region (id bigint primary key, sido varchar(20), sigungu varchar(20),"
				+ " latitude float(53), longitude float(53), nx int, ny int)");
			ResourceDatabasePopulator dataSql = new ResourceDatabasePopulator(new ClassPathResource("data.sql"));
			dataSql.setSqlScriptEncoding("UTF-8");
			dataSql.execute(local);

			String all = "select id, sido, sigungu, latitude, longitude, nx, ny from region order by id";
			assertThat(jdbcTemplate.queryForList(all)).hasSize(256).isEqualTo(localJdbc.queryForList(all));
		} finally {
			local.shutdown();
		}
	}
}
