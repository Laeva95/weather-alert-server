package com.example.weatheralert.notification.service;

import com.example.weatheralert.global.logging.RequestIds;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매분 0초에 발송 대상을 확인한다 (서울 시간 기준).
 * notification.scheduler.enabled=false면 빈이 등록되지 않는다 (테스트 프로파일).
 *
 * <p>주의: 서버를 여러 대 띄우면 각 서버가 매분 함께 실행된다. 지금은 조건부 UPDATE(claim)로
 * 같은 구독이 두 번 발송되지는 않지만, 조회/예보 호출은 서버 수만큼 중복된다. (해결책: ShedLock 등)
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "notification.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class NotificationScheduler {

	private final NotificationService notificationService;

	@Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
	public void run() {
		// 이번 분의 실행에서 나온 로그를 같은 ID(sch-xxxxxxxx)로 묶는다
		RequestIds.runWith("sch", notificationService::sendDueNotifications);
	}
}
