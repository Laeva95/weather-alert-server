package com.example.weatheralert.global.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;

/**
 * 캐시 활성화. 캐시 종류/TTL은 application.yml(spring.cache.*)에서 Caffeine으로 설정한다.
 * 코드에서는 @Cacheable 추상화만 쓰므로 나중에 Redis로 바꿔도 코드 변경이 없다.
 */
@Configuration
@EnableCaching
public class CacheConfig {
}
