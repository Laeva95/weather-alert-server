package com.example.weatheralert.subscription.dto;

import com.example.weatheralert.subscription.entity.NotificationChannel;
import java.time.LocalTime;

/**
 * 구독 등록/수정 입력값 (서비스 계층용).
 * 웹 폼(SubscriptionForm)과 나중에 앱 API 요청(Phase 6)이 모두 이 값으로 바꿔서 같은 서비스를 호출한다.
 */
public record SubscriptionCommand(
	Long regionId,
	LocalTime notifyTime,
	Integer rainProbabilityThreshold,
	Integer minTempBelow,
	Integer maxTempAbove,
	NotificationChannel channel
) {
}
