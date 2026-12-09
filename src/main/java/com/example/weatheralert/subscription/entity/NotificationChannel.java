package com.example.weatheralert.subscription.entity;

import java.util.Arrays;
import java.util.List;
import lombok.Getter;

/** 알림 채널. PUSH는 Phase 8(FCM)에서 구현하기 전까지 선택할 수 없다. */
@Getter
public enum NotificationChannel {

	LOG("로그 (개발용)", true),
	EMAIL("이메일", true),
	PUSH("앱 푸시 (준비 중)", false);

	private final String label;
	private final boolean selectable;

	NotificationChannel(String label, boolean selectable) {
		this.label = label;
		this.selectable = selectable;
	}

	public static List<NotificationChannel> selectableValues() {
		return Arrays.stream(values()).filter(NotificationChannel::isSelectable).toList();
	}
}
