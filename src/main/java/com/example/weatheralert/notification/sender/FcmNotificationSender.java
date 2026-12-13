package com.example.weatheralert.notification.sender;

import com.example.weatheralert.device.service.DeviceService;
import com.example.weatheralert.notification.dto.NotificationMessage;
import com.example.weatheralert.notification.push.PushClient;
import com.example.weatheralert.notification.push.PushClient.PushResult;
import com.example.weatheralert.subscription.entity.NotificationChannel;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 앱 푸시 발송. 회원의 모든 기기에 보내고, 한 대라도 성공하면 성공으로 본다.
 *
 * <p>EMAIL과 달리 설정(서비스 계정 키)이 없어도 빈으로 등록된다. 등록하지 않으면 LOG로 대체되어
 * 휴대폰에는 아무것도 오지 않았는데 이력에는 "성공"으로 남기 때문이다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FcmNotificationSender implements NotificationSender {

	private final DeviceService deviceService;
	private final PushClient pushClient;

	@Override
	public NotificationChannel channel() {
		return NotificationChannel.PUSH;
	}

	@Override
	public void send(NotificationMessage message) {
		List<String> installationIds = deviceService.findInstallationIds(message.memberId());
		if (installationIds.isEmpty()) {
			throw new NotificationSendException("푸시를 받을 기기가 없습니다. 앱에서 로그인하고 알림을 허용해 주세요.");
		}
		PushResult result = pushClient.send(installationIds, message.title(), message.body(), data(message));
		removeUnregistered(result.unregisteredIds());
		if (result.successCount() > 0) {
			return;
		}
		if (result.errors().isEmpty()) {
			throw new NotificationSendException("등록된 기기가 더 이상 유효하지 않습니다. 앱을 다시 실행해 주세요.");
		}
		throw new NotificationSendException("푸시 발송에 실패했습니다. (" + String.join(", ", result.errors()) + ")");
	}

	/** 앱이 알림을 눌렀을 때 열 화면을 정하는 값. FCM data는 문자열만 담을 수 있다 (이름은 docs/api-for-android.md와 같게) */
	private static Map<String, String> data(NotificationMessage message) {
		return Map.of(
			"regionId", message.regionId().toString(),
			"forecastDate", message.forecastDate().toString()); // ISO-8601: 2026-12-15
	}

	/** 정리에 실패해도 발송 결과는 바뀌지 않는다 (이미 보낸 알림이 실패로 기록되지 않게). 다음 발송 때 다시 정리된다. */
	private void removeUnregistered(List<String> installationIds) {
		if (installationIds.isEmpty()) {
			return;
		}
		try {
			deviceService.removeInvalid(installationIds);
			log.info("[푸시] 더 이상 유효하지 않은 기기 {}대 삭제", installationIds.size());
		} catch (RuntimeException e) {
			log.warn("[푸시] 유효하지 않은 기기 삭제 실패", e);
		}
	}
}
