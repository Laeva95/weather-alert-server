package com.example.weatheralert.subscription.dto;

import com.example.weatheralert.subscription.entity.NotificationChannel;
import com.example.weatheralert.subscription.entity.Subscription;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** 구독 조회 결과. 엔티티 대신 화면/API로 내보낸다. */
public record SubscriptionResponse(
	Long id,
	Long regionId,
	String regionName,
	LocalTime notifyTime,
	Integer rainProbabilityThreshold,
	Integer minTempBelow,
	Integer maxTempAbove,
	NotificationChannel channel,
	boolean enabled,
	LocalDate lastSentDate
) {

	/** region을 읽으므로 트랜잭션 안에서, region이 fetch join된 엔티티로 호출해야 한다. */
	public static SubscriptionResponse from(Subscription s) {
		return new SubscriptionResponse(s.getId(), s.getRegion().getId(), s.getRegion().getFullName(),
			s.getNotifyTime(), s.getRainProbabilityThreshold(), s.getMinTempBelow(), s.getMaxTempAbove(),
			s.getChannel(), s.isEnabled(), s.getLastSentDate());
	}

	/** 화면 표시용: 어느 날 예보로 판정하는지 */
	public String forecastDayLabel() {
		return Subscription.forecastsTomorrow(notifyTime) ? "내일 예보" : "오늘 예보";
	}

	/** 화면 표시용 조건 문장 목록. 예: ["강수확률 60% 이상", "최저기온 0℃ 이하"] */
	public List<String> conditionTexts() {
		List<String> texts = new ArrayList<>();
		if (rainProbabilityThreshold != null) {
			texts.add("강수확률 %d%% 이상".formatted(rainProbabilityThreshold));
		}
		if (minTempBelow != null) {
			texts.add("최저기온 %d℃ 이하".formatted(minTempBelow));
		}
		if (maxTempAbove != null) {
			texts.add("최고기온 %d℃ 이상".formatted(maxTempAbove));
		}
		return texts;
	}
}
