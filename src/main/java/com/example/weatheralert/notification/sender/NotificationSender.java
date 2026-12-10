package com.example.weatheralert.notification.sender;

import com.example.weatheralert.notification.dto.NotificationMessage;
import com.example.weatheralert.subscription.entity.NotificationChannel;

/**
 * 알림 발송 방법을 추상화한 인터페이스 (CLAUDE.md 3-6).
 * 구현체: LogNotificationSender(LOG), EmailNotificationSender(EMAIL), Phase 8에서 FcmNotificationSender(PUSH).
 * 새 채널을 추가해도 스케줄러/서비스 코드는 바뀌지 않는다.
 */
public interface NotificationSender {

	/** 이 발송기가 담당하는 채널 */
	NotificationChannel channel();

	/** 발송. 실패하면 예외를 던진다 (호출하는 쪽에서 이력에 실패로 기록). */
	void send(NotificationMessage message);
}
