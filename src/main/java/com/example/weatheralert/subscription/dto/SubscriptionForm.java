package com.example.weatheralert.subscription.dto;

import com.example.weatheralert.subscription.entity.NotificationChannel;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

/** 웹 화면의 구독 등록/수정 폼 (Thymeleaf th:field 바인딩용 getter/setter 클래스) */
@Getter
@Setter
@NoArgsConstructor
public class SubscriptionForm {

	@NotNull(message = "지역을 선택해 주세요.")
	private Long regionId;

	// <input type="time">은 "07:00"을 보낸다. 초까지 오는 브라우저도 있어서 보조 패턴을 둔다.
	@NotNull(message = "알림 시각을 입력해 주세요.")
	@DateTimeFormat(pattern = "HH:mm", fallbackPatterns = "HH:mm:ss")
	private LocalTime notifyTime = LocalTime.of(7, 0);

	@Min(value = 0, message = "강수확률은 0~100 사이로 입력해 주세요.")
	@Max(value = 100, message = "강수확률은 0~100 사이로 입력해 주세요.")
	private Integer rainProbabilityThreshold;

	@Min(value = -50, message = "기온은 -50~50 사이로 입력해 주세요.")
	@Max(value = 50, message = "기온은 -50~50 사이로 입력해 주세요.")
	private Integer minTempBelow;

	@Min(value = -50, message = "기온은 -50~50 사이로 입력해 주세요.")
	@Max(value = 50, message = "기온은 -50~50 사이로 입력해 주세요.")
	private Integer maxTempAbove;

	@NotNull(message = "알림 채널을 선택해 주세요.")
	private NotificationChannel channel = NotificationChannel.LOG;

	/** 조건 3개 중 최소 1개 (오류는 필드가 아니라 폼 전체 오류로 표시) */
	@AssertTrue(message = "알림 조건을 하나 이상 입력해 주세요.")
	public boolean isAnyConditionPresent() {
		return rainProbabilityThreshold != null || minTempBelow != null || maxTempAbove != null;
	}

	public SubscriptionCommand toCommand() {
		return new SubscriptionCommand(regionId, notifyTime, rainProbabilityThreshold, minTempBelow, maxTempAbove,
			channel);
	}

	public static SubscriptionForm from(SubscriptionResponse response) {
		SubscriptionForm form = new SubscriptionForm();
		form.regionId = response.regionId();
		form.notifyTime = response.notifyTime();
		form.rainProbabilityThreshold = response.rainProbabilityThreshold();
		form.minTempBelow = response.minTempBelow();
		form.maxTempAbove = response.maxTempAbove();
		form.channel = response.channel();
		return form;
	}
}
