package com.example.weatheralert.notification.sender;

import com.example.weatheralert.notification.dto.NotificationMessage;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 콘솔 로그로 "발송"한다. 개발용 기본 채널이자, 이메일이 설정되지 않았을 때의 대체 발송기 */
@Slf4j
@Component
public class LogNotificationSender implements NotificationSender {

	@Override
	public NotificationChannel channel() {
		return NotificationChannel.LOG;
	}

	@Override
	public void send(NotificationMessage message) {
		log.info("[알림 발송][LOG] 받는 사람: {}({})\n제목: {}\n{}", message.nickname(), message.toEmail(),
			message.title(), message.body());
	}
}
