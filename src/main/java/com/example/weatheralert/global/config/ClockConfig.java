package com.example.weatheralert.global.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 프로젝트 전체의 "현재 시각" 기준.
 * LocalDateTime.now()를 직접 부르지 않고 이 Clock을 주입받아 쓰면
 * 테스트에서 시각을 고정할 수 있다.
 */
@Configuration
public class ClockConfig {

	public static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

	@Bean
	public Clock clock() {
		return Clock.system(SEOUL);
	}
}
