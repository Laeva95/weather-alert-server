package com.example.weatheralert.notification.dto;

import com.example.weatheralert.notification.entity.NotificationHistory;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record NotificationHistoryResponse(
	Long id,
	Long subscriptionId,
	String regionName,
	LocalDate forecastDate,
	NotificationChannel channel,
	String message,
	boolean success,
	String failReason,
	boolean test,
	LocalDateTime sentAt,
	int bundleSize
) {

	public static NotificationHistoryResponse from(NotificationHistory h) {
		return new NotificationHistoryResponse(h.getId(), h.getSubscriptionId(), h.getRegionName(),
			h.getForecastDate(), h.getChannel(), h.getMessage(), h.isSuccess(), h.getFailReason(), h.isTest(),
			h.getSentAt(), h.getBundleSize() == null ? 1 : h.getBundleSize());
	}
}
