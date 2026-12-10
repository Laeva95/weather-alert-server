package com.example.weatheralert.notification.dto;

import com.example.weatheralert.subscription.entity.Subscription;

/** 판정에 쓰는 조건 3개 (null = 사용 안 함). 엔티티 없이 판정 로직을 테스트하기 위한 값 객체 */
public record AlertCondition(Integer rainProbabilityThreshold, Integer minTempBelow, Integer maxTempAbove) {

	public static AlertCondition from(Subscription s) {
		return new AlertCondition(s.getRainProbabilityThreshold(), s.getMinTempBelow(), s.getMaxTempAbove());
	}
}
