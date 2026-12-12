package com.example.weatheralert.global.cleanup;

import com.example.weatheralert.global.logging.RequestIds;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매일 새벽 3시 30분(서울)에 오래된 데이터를 정리한다.
 * 알림이 몰리는 아침 시간과 겹치지 않게, 사용자가 가장 적은 시간대에 돌린다.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "cleanup.enabled", havingValue = "true", matchIfMissing = true)
public class DataCleanupScheduler {

	private final DataCleanupService cleanupService;

	@Scheduled(cron = "0 30 3 * * *", zone = "Asia/Seoul")
	public void run() {
		RequestIds.runWith("cleanup", cleanupService::cleanUp);
	}
}
