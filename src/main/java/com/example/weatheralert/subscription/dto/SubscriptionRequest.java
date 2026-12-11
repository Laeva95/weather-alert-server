package com.example.weatheralert.subscription.dto;

import com.example.weatheralert.subscription.entity.NotificationChannel;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;

/**
 * 앱의 알림 등록/수정 요청 (웹 SubscriptionForm과 같은 규칙).
 * <pre>
 * { "regionId": 1, "notifyTime": "07:00", "rainProbabilityThreshold": 60,
 *   "minTempBelow": null, "maxTempAbove": null, "channel": "LOG" }
 * </pre>
 */
public record SubscriptionRequest(
	@NotNull(message = "지역을 선택해 주세요.")
	Long regionId,

	@NotNull(message = "알림 시각을 입력해 주세요.")
	LocalTime notifyTime,

	@Min(value = 0, message = "강수확률은 0~100 사이로 입력해 주세요.")
	@Max(value = 100, message = "강수확률은 0~100 사이로 입력해 주세요.")
	Integer rainProbabilityThreshold,

	@Min(value = -50, message = "기온은 -50~50 사이로 입력해 주세요.")
	@Max(value = 50, message = "기온은 -50~50 사이로 입력해 주세요.")
	Integer minTempBelow,

	@Min(value = -50, message = "기온은 -50~50 사이로 입력해 주세요.")
	@Max(value = 50, message = "기온은 -50~50 사이로 입력해 주세요.")
	Integer maxTempAbove,

	@NotNull(message = "알림 채널을 선택해 주세요.")
	NotificationChannel channel
) {

	/** 조건 3개 중 최소 1개 */
	@AssertTrue(message = "알림 조건을 하나 이상 입력해 주세요.")
	public boolean isAnyConditionPresent() {
		return rainProbabilityThreshold != null || minTempBelow != null || maxTempAbove != null;
	}

	public SubscriptionCommand toCommand() {
		return new SubscriptionCommand(regionId, notifyTime, rainProbabilityThreshold, minTempBelow, maxTempAbove,
			channel);
	}
}
