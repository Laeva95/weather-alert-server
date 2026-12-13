package com.example.weatheralert.subscription.entity;

import java.util.Arrays;
import java.util.List;
import lombok.Getter;

/** 알림 채널. PUSH는 회원이 앱에서 등록한 모든 기기로 보낸다 (FCM). */
@Getter
public enum NotificationChannel {

	LOG("로그 (개발용)", true),
	EMAIL("이메일", true),
	PUSH("앱 푸시", true);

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
