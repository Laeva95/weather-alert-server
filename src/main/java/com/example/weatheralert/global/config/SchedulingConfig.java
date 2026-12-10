package com.example.weatheralert.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** @Scheduled 활성화 (알림 스케줄러). 시간대는 각 @Scheduled의 zone = "Asia/Seoul"로 지정한다. */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
