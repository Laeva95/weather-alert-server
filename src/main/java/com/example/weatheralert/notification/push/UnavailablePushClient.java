package com.example.weatheralert.notification.push;

import com.example.weatheralert.notification.sender.NotificationSendException;
import java.util.Collection;
import java.util.Map;

/** 서비스 계정 키가 없을 때 쓰는 클라이언트. 서버는 정상으로 켜지고, 푸시를 보낼 때만 이유와 함께 실패한다. */
public class UnavailablePushClient implements PushClient {

	@Override
	public PushResult send(Collection<String> installationIds, String title, String body, Map<String, String> data) {
		throw new NotificationSendException("서버에 푸시 발송 설정이 없어 보내지 못했습니다.");
	}
}
