package com.example.weatheralert.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

/** Spring Framework 7 내장 @Retryable / @ConcurrencyLimit 활성화 (spring-retry 라이브러리 불필요). */
@Configuration
@EnableResilientMethods
public class RetryConfig {
}
