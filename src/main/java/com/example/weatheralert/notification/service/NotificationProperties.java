package com.example.weatheralert.notification.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * application.yml의 notification.* 설정
 *
 * @param catchUpMinutes  서버가 꺼져 있다 켜졌을 때, 이 시간(분) 안에 지난 알림만 늦게라도 보낸다
 * @param testSendEnabled "지금 테스트 발송" 버튼 사용 여부 (local에서만 true)
 */
@ConfigurationProperties("notification")
public record NotificationProperties(
	@DefaultValue("120") int catchUpMinutes,
	@DefaultValue("false") boolean testSendEnabled
) {
}
