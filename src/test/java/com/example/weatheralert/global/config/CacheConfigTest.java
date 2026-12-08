package com.example.weatheralert.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class CacheConfigTest {

	@Autowired
	private CacheManager cacheManager;

	@Test
	@DisplayName("캐시 구현체는 Caffeine이고 kmaForecast 캐시가 있다")
	void caffeine_캐시() {
		assertThat(cacheManager).isInstanceOf(CaffeineCacheManager.class);
		assertThat(cacheManager.getCache("kmaForecast")).isNotNull();
	}
}
